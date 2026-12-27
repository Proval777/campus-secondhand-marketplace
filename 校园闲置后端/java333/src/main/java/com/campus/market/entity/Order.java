package com.campus.market.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("orders")
public class Order {
    @TableId(type = IdType.AUTO)
    private Long id;
    private String orderNo;
    private Long buyerId;
    private Long sellerId;
    private BigDecimal totalAmount;
    private String status;
    private String contactPhone;
    private String tradeLocation;
    private String buyerRemark;
    private String buyerName;
    private String refundReason;
    private BigDecimal refundAmount;
    private String refundPreviousStatus;
    private LocalDateTime refundRequestedAt;
    private LocalDateTime refundedAt;
    private LocalDateTime remindedAt;
    private LocalDateTime paidAt;
    private LocalDateTime completedAt;
    private LocalDateTime cancelledAt;
    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;
    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;
}
