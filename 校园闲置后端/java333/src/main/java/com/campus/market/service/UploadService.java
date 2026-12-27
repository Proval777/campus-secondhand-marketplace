package com.campus.market.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.campus.market.common.BusinessException;
import com.campus.market.entity.UploadedFile;
import com.campus.market.mapper.UploadedFileMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.*;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class UploadService {
    private final UploadedFileMapper files;
    @Value("${app.upload-dir:./data/uploads}") private String uploadDir;
    public record Result(String url) {}

    public Result save(Long userId, MultipartFile file) {
        if (file.isEmpty() || file.getSize() > 10 * 1024 * 1024)
            throw BusinessException.badRequest("图片不能为空且不能超过 10 MB");
        Path output = null;
        try (var input = ImageIO.createImageInputStream(file.getInputStream())) {
            var readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) throw BusinessException.badRequest("请选择有效的 JPG 或 PNG 图片");
            var reader = readers.next();
            BufferedImage image;
            try {
                reader.setInput(input);
                String format = reader.getFormatName();
                if (!List.of("JPEG", "PNG").contains(format.toUpperCase()))
                    throw BusinessException.badRequest("请选择 JPG 或 PNG 图片");
                if ((long) reader.getWidth(0) * reader.getHeight(0) > 24_000_000)
                    throw BusinessException.badRequest("图片像素过大，请压缩后重试");
                image = reader.read(0);
            } finally {
                reader.dispose();
            }
            var directory = Path.of(uploadDir).toAbsolutePath().normalize();
            Files.createDirectories(directory);
            String filename = UUID.randomUUID() + ".png";
            output = directory.resolve(filename);
            if (!ImageIO.write(image, "png", output.toFile()))
                throw new IOException("图片编码失败");
            var record = new UploadedFile();
            record.setUserId(userId);
            record.setUrl("/uploads/" + filename);
            files.insert(record);
            return new Result(record.getUrl());
        } catch (IOException e) {
            cleanup(output);
            throw BusinessException.badRequest("图片处理失败，请选择其他照片重试");
        } catch (RuntimeException e) {
            cleanup(output);
            throw e;
        }
    }

    public void requireOwned(Long userId, List<String> urls) {
        if (urls == null || urls.isEmpty()) throw BusinessException.badRequest("请至少上传一张商品照片");
        long count = files.selectCount(Wrappers.<UploadedFile>lambdaQuery()
                .eq(UploadedFile::getUserId, userId).in(UploadedFile::getUrl, urls));
        if (count != urls.stream().distinct().count())
            throw BusinessException.badRequest("请使用当前账号上传的商品照片");
    }

    private void cleanup(Path file) {
        if (file == null) return;
        try { Files.deleteIfExists(file); } catch (IOException ignored) { /* A failed write may leave an orphan file. */ }
    }
}
