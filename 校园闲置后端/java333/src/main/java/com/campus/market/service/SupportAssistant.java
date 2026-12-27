package com.campus.market.service;

import com.campus.market.dto.ChatDtos;
import com.campus.market.dto.OrderDtos;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import java.util.List;
import java.util.Map;

/** Local knowledge assistant: responses use platform rules and the authenticated user's data. */
@Service
@RequiredArgsConstructor
public class SupportAssistant {
    private final OrderService orders;
    public record Answer(String content, String action, Long targetId) {
        Answer(String content, String action) { this(content, action, null); }
    }
    private boolean has(String text, String... words) {
        for (var word : words) if (text.contains(word)) return true;
        return false;
    }
    private String normalize(String question) {
        return question.toLowerCase(java.util.Locale.ROOT).replaceAll("\\s+", "");
    }
    private boolean needsHuman(String question) {
        return has(question, "人工", "投诉", "举报", "诈骗", "被骗", "解决不了", "没解决", "押金", "隐私");
    }
    private boolean asksAboutOrder(String question) {
        return has(question, "订单", "取货", "退款", "售后", "取消", "退货", "交易完成", "提醒卖家");
    }
    boolean usesLocalAnswer(String question) {
        String normalized = normalize(question);
        return needsHuman(normalized) || asksAboutOrder(normalized);
    }
    private Answer productAnswer(ChatDtos.ProductInfo product) {
        return new Answer("关于「" + product.title() + "」\n标价：¥" + product.price() + "；成色：" + product.condition()
                + "；剩余库存：" + product.stock() + "；状态：" + Map.of("ON_SALE", "在售", "OFF_SHELF", "已下架", "SOLD", "已售罄").getOrDefault(product.status(), product.status())
                + "\n交接地点：" + product.location() + "\n商品描述："
                + (product.description().length() > 1200 ? product.description().substring(0,1200) + "…（完整内容见商品详情）" : product.description())
                + "\n\n以上为卖家发布的信息。未写明的瑕疵、配件、议价及具体取货时间，需要在“联系卖家”会话中由商家确认，我不能代替商家承诺。", "MERCHANT");
    }
    public Answer answer(Long userId, String question, ChatDtos.ProductInfo product, Long orderId) {
        String q = normalize(question);
        // Authorization is enforced before an attached order is used, regardless of the question's wording.
        OrderDtos.View attached = orderId == null ? null : orders.detail(userId, orderId);
        if (has(q, "人工", "投诉", "举报", "诈骗", "被骗", "解决不了", "没解决"))
            return new Answer("请保留商品描述、站内聊天和交易凭证，不要继续转账。可以提交人工工单，说明情况并在这里查看回复。有财产损失请及时联系校方保卫部门或警方。", "TICKET");
        if (has(q, "求购", "找不到想买"))
            return new Answer("打开“校园求购”，填写商品分类、预算和关键词。系统会从同校区在售商品中查找符合预算的匹配，卖家也能直接推荐自己的商品。收到回复后可在消息中心沟通。找到后，在“我的求购”结束这条需求。", "WANTS");
        if (has(q, "不回", "没回复", "未回复", "联系不上", "没回应", "不回复")) {
            if (product != null && attached == null)
                return new Answer("可以回到该商品的咨询会话，补充你方便见面的时间或需要确认的细节。对方仍未回复时，可以在客服里提交问题记录。", "MERCHANT");
            return new Answer("可以打开商品会话，查看是否有回复，或补充你方便见面的时间。有待取货订单时，可在订单详情取消未交接的订单。遇到纠纷可在客服中提交问题记录。", "MERCHANT_INBOX");
        }
        if (product != null && attached == null && !has(q, "订单", "退款", "售后", "发布", "上传")
                && has(q, "商品", "成色", "价格", "多少", "配件", "瑕疵", "还在", "在哪", "面交", "详情", "介绍", "便宜", "议价", "包邮", "取货", "地点", "实拍"))
            return productAnswer(product);
        if (asksAboutOrder(q)
                || (attached != null && has(q, "这个", "这笔", "进度", "状态", "什么时候"))) {
            if (attached == null) {
                var mine = orders.mine(userId, "buyer", null);
                var selling = orders.mine(userId, "seller", null);
                long ready = mine.stream().filter(o -> List.of("READY_FOR_PICKUP", "PAID", "PENDING_PAYMENT").contains(o.status())).count();
                long refund = mine.stream().filter(o -> "REFUND_REQUESTED".equals(o.status())).count();
                String summary = "你有 " + mine.size() + " 笔买入订单（" + ready + " 笔待取货、" + refund + " 笔售后处理中），" + selling.size() + " 笔卖出订单。";
                String guidance = has(q, "退款", "售后", "退货")
                        ? "进入“我的订单 → 查看详情 → 申请售后”，填写原因，由卖家审核。审核通过后平台恢复库存并更新订单状态；当前没有接入在线支付，线下款项需要双方协商退还。"
                        : has(q, "取消") ? "未完成交接且未进入售后时，可在订单详情取消订单，系统会恢复库存。已完成订单请申请售后。"
                        : "在订单详情查看取货地点、状态和提醒记录。通过商品咨询与卖家约定时间，当面验货后再确认完成。选择下方具体订单后，我可以进一步解释该笔订单。";
                return new Answer(summary + "\n\n" + guidance, "ORDERS");
            }
            String status = Map.of("READY_FOR_PICKUP", "待取货", "PAID", "待取货", "PENDING_PAYMENT", "待取货",
                    "COMPLETED", "交易完成", "CANCELLED", "已取消", "REFUND_REQUESTED", "售后处理中", "REFUNDED", "退款流程已完成")
                    .getOrDefault(attached.status(), attached.status());
            String advice = switch (attached.status()) {
                case "REFUND_REQUESTED" -> attached.sellerId().equals(userId)
                        ? "你是卖家，可在订单详情查看原因并同意或拒绝申请，请先与买家沟通。"
                        : "已提交申请，等待卖家审核。请通过商品咨询协商退货；无法协商可提交问题记录。";
                case "COMPLETED" -> "该订单已完成；如有质量或描述问题，可在订单详情申请售后并说明原因。";
                case "CANCELLED" -> "该订单已取消，库存已按取消流程恢复。如仍需购买，请重新查看商品库存后下单。";
                case "REFUNDED" -> "平台售后流程已完成。当前交易为线下付款，实际款项请与对方核对。";
                default -> attached.pickupTime() == null
                        ? "还没有确认面交时间。商品标注的交接地点：" + attached.tradeLocation()
                          + "。可在订单详情点击“与卖家约面交”，当面验货后再确认取货。"
                        : "双方已确认在 " + attached.pickupTime().format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"))
                          + "（北京时间）到“" + attached.confirmedPickupLocation() + "”面交。请当面验货后确认取货。";
            };
            return new Answer("订单 " + attached.orderNo() + "\n当前状态：" + status + "\n金额：¥" + attached.totalAmount() + "\n\n" + advice, "ORDER_DETAIL", attached.id());
        }
        if (has(q, "发布", "上传", "照片", "图片", "上架", "下架", "库存", "编辑商品"))
            return new Answer("发布商品：点击“发布闲置”，上传至少一张清晰实拍照片，填写标题、分类、价格、成色和描述后发布。图片使用 JPG、PNG 或 WebP，单张不超过 10 MB，最多 6 张。\n\n在“我的闲置”切换在售、已售罄、已下架，使用上架/下架按钮管理商品。库存为零的商品不能直接重新上架。请在描述中写明瑕疵、配件和取货地点。", "INVENTORY");
        if (has(q, "登录", "学号", "认证", "学校", "校区", "资料", "头像"))
            return new Answer("登录时选择学校、校区，并填写姓名和 6–20 位数字学号。左侧学校按钮可以切换校区，商品列表只展示所选学校和校区的在售商品。个人中心 → 编辑资料可修改姓名、专业、年级和简介。\n\n目前使用校园信息登录，尚未接入学校统一身份认证，请勿将填写学号视为已通过学校官方认证。", "PROFILE");
        if (has(q, "收藏", "爱心"))
            return new Answer("点击商品右上角的爱心即可收藏，爱心会变红；再次点击取消收藏。收藏记录保存在当前登录账号下，刷新页面后仍会保留。", "HOME");
        if (has(q, "购物车", "购买", "结算", "支付", "付款", "运费", "配送"))
            return new Answer("在商品详情加入购物车，再到购物车结算，系统会按卖家生成订单并扣减可售库存。目前采用校内当面交接和线下付款，尚未接入微信/支付宝在线支付，也没有平台配送服务。请先验货再付款，不要向陌生链接支付押金。", "HOME");
        if (has(q, "商家", "卖家", "联系", "消息", "聊天"))
            return new Answer("打开任意商品，点击“联系卖家”即可进入该商品专属会话，询问成色、配件、价格和交接时间。卖家登录自己的账号，在“消息中心”查看并回复，双方消息会保存在服务器。示例商品的卖家账号没有真人值守，因此不保证回复。", product == null ? "HOME" : "MERCHANT");
        if (has(q, "安全", "骗", "保障", "押金", "隐私"))
            return new Answer("建议在校内公共地点当面验货、交接和付款，核对配件及功能；不要透露登录信息、验证码或身份证照片，不要打开陌生收款链接或预付押金。平台当前不提供资金担保。发生纠纷请保存聊天和订单凭证，可提交问题记录，必要时联系校方或警方。", "TICKET");
        if (has(q, "你好", "您好", "帮助", "怎么用", "功能"))
            return new Answer("你好，我是拾光集虚拟客服，基于平台知识库和你当前账号的信息提供帮助。可以问我：怎么发布商品、如何联系卖家、订单如何取货、怎么申请售后、切换学校校区。选中具体订单后，我也能解释它的当前状态。", null);
        return new Answer("请补充你在哪个页面、遇到什么提示，涉及订单时选择下方对应订单。常见流程可以继续问我，仍需协助时可以提交人工工单。", "TICKET");
    }
}
