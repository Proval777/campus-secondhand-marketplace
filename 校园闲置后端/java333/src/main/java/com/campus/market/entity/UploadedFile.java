package com.campus.market.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;
import java.time.LocalDateTime;

@Data
@TableName("uploaded_files")
public class UploadedFile {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long userId;
    private String url;
    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;
}
