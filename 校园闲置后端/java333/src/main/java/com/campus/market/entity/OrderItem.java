package com.campus.market.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;
import java.math.BigDecimal;

@Data
@TableName("order_items")
public class OrderItem {
    @TableId(type = IdType.AUTO) private Long id;
    private Long orderId;
    private Long productId;
    private String productTitle;
    private String productImage;
    private String conditionLevel;
    private String school;
    private String campus;
    private String tradeLocation;
    private String sellerName;
    private BigDecimal unitPrice;
    private Integer quantity;
    private BigDecimal subtotal;
}
