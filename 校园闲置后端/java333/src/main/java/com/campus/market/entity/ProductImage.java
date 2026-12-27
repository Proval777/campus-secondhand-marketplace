package com.campus.market.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

@Data
@TableName("product_images")
public class ProductImage {
    @TableId(type = IdType.AUTO) private Long id;
    private Long productId;
    private String imageUrl;
    private Integer sortNo;
}
