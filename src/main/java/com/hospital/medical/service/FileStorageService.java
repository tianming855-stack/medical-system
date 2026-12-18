package com.hospital.medical.service;

import com.hospital.medical.config.UploadProperties;
import com.hospital.medical.entity.MedicalFile;
import com.hospital.medical.exception.BizException;
import com.hospital.medical.mapper.MedicalFileMapper;
import com.hospital.medical.security.LoginUser;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

/**
 * 医疗影像 / 处方图片存储服务。
 *
 * 校验分四层，任何一层不过都拒绝：
 * 1) 扩展名白名单（防伪装成图片的可执行文件）；
 * 2) Content-Type 白名单；
 * 3) 文件头魔数（防止改扩展名绕过）；
 * 4) 大小上限（应用层再校验一次，不依赖容器配置）。
 *
 * 落盘文件名用 UUID 重命名，原始文件名只入库展示，
 * 从根上避免 ../ 路径穿越与同名覆盖。
 */
@Service
public class FileStorageService {

    private static final Logger log = LoggerFactory.getLogger(FileStorageService.class);
    private static final DateTimeFormatter NO_FORMAT = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");
    private static final Set<String> ALLOWED_CONTENT_TYPES = Set.of(
            "image/jpeg", "image/png", "image/bmp", "image/webp", "image/x-ms-bmp", "image/jpg");

    private final UploadProperties props;
    private final MedicalFileMapper mapper;
    private final Path root;

    public FileStorageService(UploadProperties props, MedicalFileMapper mapper) {
        this.props = props;
        this.mapper = mapper;
        this.root = Paths.get(props.getDir()).toAbsolutePath().normalize();
        try {
            Files.createDirectories(root);
            log.info("文件存储根目录：{}", root);
        } catch (IOException e) {
            log.error("创建上传目录失败：{}", e.getMessage());
        }
    }

    public MedicalFile store(MultipartFile file, String bizType, Long bizId, LoginUser user) {
        if (file == null || file.isEmpty()) {
            throw new BizException(400, "上传文件不能为空");
        }
        if (file.getSize() > props.getMaxSize()) {
            throw new BizException(413, "文件超过大小上限 " + (props.getMaxSize() / 1024 / 1024) + " MB");
        }
        String original = file.getOriginalFilename() == null ? "unnamed" : file.getOriginalFilename();
        // 只取最后一段，去掉客户端可能携带的目录信息
        original = original.replace("\\", "/");
        original = original.substring(original.lastIndexOf('/') + 1);
        String ext = extensionOf(original);
        if (!props.extList().contains(ext)) {
            throw new BizException(400, "不支持的文件格式，仅允许 " + props.getAllowedExt());
        }
        String contentType = file.getContentType() == null ? "" : file.getContentType().toLowerCase(Locale.ROOT);
        if (!ALLOWED_CONTENT_TYPES.contains(contentType)) {
            throw new BizException(400, "文件内容类型不允许：" + contentType);
        }

        byte[] head = readHead(file, 16);
        if (!magicMatches(ext, head)) {
            throw new BizException(400, "文件内容与扩展名不符，已拒绝上传");
        }

        String type = normalizeBizType(bizType);
        String datePath = LocalDate.now().format(DateTimeFormatter.ofPattern("yyyy/MM/dd"));
        String storedName = UUID.randomUUID().toString().replace("-", "") + "." + ext;
        Path targetDir = root.resolve(datePath).normalize();
        if (!targetDir.startsWith(root)) {
            throw new BizException(400, "非法的存储路径");
        }

        try {
            Files.createDirectories(targetDir);
            Path target = targetDir.resolve(storedName);
            try (InputStream in = file.getInputStream()) {
                Files.copy(in, target, StandardCopyOption.REPLACE_EXISTING);
            }
            MedicalFile record = new MedicalFile();
            record.setFileNo("F" + LocalDateTime.now().format(NO_FORMAT)
                    + String.format("%03d", (int) (Math.random() * 1000)));
            record.setOriginalName(original);
            record.setStoredName(storedName);
            record.setFilePath(datePath + "/" + storedName);
            record.setFileUrl(props.getUrlPrefix() + "/" + datePath + "/" + storedName);
            record.setBizType(type);
            record.setBizId(bizId);
            record.setContentType(contentType);
            record.setFileSize(file.getSize());
            record.setSha256(sha256(target));
            record.setUploaderId(user == null ? null : user.getUserId());
            record.setUploaderName(user == null ? null : user.getRealName());
            record.setStatus((byte) 1);
            record.setCreatedTime(LocalDateTime.now());
            mapper.insert(record);
            log.info("文件入库 {} -> {}（{} 字节）", original, record.getFileUrl(), record.getFileSize());
            return record;
        } catch (IOException e) {
            throw new BizException(500, "文件保存失败：" + e.getMessage());
        }
    }

    public MedicalFile getById(Long id) {
        MedicalFile f = mapper.selectById(id);
        if (f == null || f.getStatus() == null || f.getStatus() != 1) {
            throw new BizException(404, "文件不存在或已删除");
        }
        return f;
    }

    /** 逻辑删除并移除磁盘文件，磁盘删除失败只记日志，不回滚数据库状态 */
    public void delete(Long id) {
        MedicalFile f = getById(id);
        f.setStatus((byte) 0);
        mapper.updateById(f);
        try {
            Files.deleteIfExists(root.resolve(f.getFilePath()).normalize());
        } catch (IOException e) {
            log.warn("删除磁盘文件失败 {}：{}", f.getFilePath(), e.getMessage());
        }
    }

    private String normalizeBizType(String bizType) {
        String t = bizType == null ? "" : bizType.trim().toUpperCase(Locale.ROOT);
        if (!t.equals("IMAGING") && !t.equals("PRESCRIPTION")) {
            throw new BizException(400, "业务类型只能是 IMAGING（医学影像）或 PRESCRIPTION（处方图片）");
        }
        return t;
    }

    private String extensionOf(String name) {
        int i = name.lastIndexOf('.');
        if (i < 0 || i == name.length() - 1) {
            throw new BizException(400, "文件缺少扩展名");
        }
        return name.substring(i + 1).toLowerCase(Locale.ROOT);
    }

    private byte[] readHead(MultipartFile file, int len) {
        try (InputStream in = file.getInputStream()) {
            return in.readNBytes(len);
        } catch (IOException e) {
            throw new BizException(500, "读取文件失败：" + e.getMessage());
        }
    }

    /** 魔数比对：内容与扩展名不一致时拒绝，防止改后缀上传非图片文件 */
    private boolean magicMatches(String ext, byte[] h) {
        if (h == null || h.length < 4) {
            return false;
        }
        return switch (ext) {
            case "jpg", "jpeg" -> (h[0] & 0xFF) == 0xFF && (h[1] & 0xFF) == 0xD8 && (h[2] & 0xFF) == 0xFF;
            case "png" -> (h[0] & 0xFF) == 0x89 && h[1] == 'P' && h[2] == 'N' && h[3] == 'G';
            case "bmp" -> h[0] == 'B' && h[1] == 'M';
            case "webp" -> h[0] == 'R' && h[1] == 'I' && h[2] == 'F' && h[3] == 'F'
                    && h.length >= 12 && h[8] == 'W' && h[9] == 'E' && h[10] == 'B' && h[11] == 'P';
            default -> false;
        };
    }

    private String sha256(Path file) throws IOException {
        try (InputStream in = Files.newInputStream(file)) {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) {
                md.update(buf, 0, n);
            }
            return HexFormat.of().formatHex(md.digest());
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IOException("SHA-256 不可用", e);
        }
    }
}
