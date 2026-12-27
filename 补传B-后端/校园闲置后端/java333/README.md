# 拾光集后端

Spring Boot 3.3.5、Java 17+、MyBatis-Plus、Flyway 和 JWT。接口已对应 Vue 前端的学校校区选择、资料、商品照片、商品上下架、收藏、购物车、买卖双方订单和售后记录。

校内小范围试用可使用项目根目录的 Docker Compose 配置。它需要在册同学的个人访问码，部署与数据备份见 [试用部署说明](../../deploy/README.md)。

## 在 IDEA 启动

1. 打开本目录的 `pom.xml`，重新加载 Maven。
2. Project SDK 与 Maven Runner 的 JRE 选择 Java 17 或 21。
3. 运行 `com.campus.market.CampusMarketApplication`。
4. 默认端口为 8080，接口文档在 http://localhost:8080/swagger-ui.html 。

默认启用 `local` 配置，使用本地 H2 文件数据库，无需另装数据库。在当前工程中，IDEA、Maven 和 JAR 启动都会使用外层 `校园闲置后端/data/campus-market.mv.db`，照片存储在同一目录下的 `uploads/`。启动工作目录变化不会再创建另一份空库。可通过 `APP_DATA_DIR` 环境变量指定其他数据目录。单独部署 JAR 时默认在 JAR 所在目录创建 `data/`。数据库和照片需要一起备份，单个文件数据库同时只启动一个后端实例。

可以在终端使用 Java 17+ 和项目自带 Maven Wrapper运行：

```powershell
.\mvnw.cmd spring-boot:run
```

## 连接前端

前端目录为相邻的 `校园闲置前端`。前端默认请求 `http://localhost:8080`，启动前端的 `npm run dev` 或打开 Live Server 的 `dist/index.html` 即可联调。

登录后可自行发布商品并上传照片，另一个账号可以购买。不能购买自己发布的商品。此前仅保存在网页内存中的演示订单不会进入数据库。

需要示例商品时，在后端启动后使用 PowerShell 7 执行 `./database/import-demo.ps1`。脚本提供 30 件示例商品和照片，覆盖全部 6 个分类，默认学校为安徽信息工程学院、新芜校区。商品标题和描述明确标注“示例”。也可使用 `-School`、`-Campus` 参数指定其他学校和校区。

要为自己的账号补充个人记录，执行 `./database/import-demo.ps1 -TargetStudentId '你的学号' -TargetName '账号当前姓名'`。其中 2 件在售商品归到该账号，另补 2 件已下架和 2 件已售罄商品。脚本通过实际下单、完成交易和申请售后的接口生成订单，让个人买入和卖出记录都能查看。重复执行时使用相同参数，脚本会按商品标题和订单备注跳过已有记录，不会重复创建，也不会清空已有订单。

之前在 `java333/data/` 生成的联调文件仍保留原位，没有覆盖或删除。该目录与当前 IDEA 的数据库相互独立。

## 切换 MySQL

管理员执行 `database/create_database.sql` 创建数据库和应用账号。在 IDEA 的环境变量中设置以下变量，再启动：

```text
SPRING_PROFILES_ACTIVE=mysql
DB_URL=jdbc:mysql://localhost:3306/campus_market?useUnicode=true&characterEncoding=utf8&serverTimezone=Asia/Shanghai&allowPublicKeyRetrieval=true&useSSL=false
DB_USERNAME=campus_app
DB_PASSWORD=自行配置的数据库密码
JWT_SECRET=自行生成的至少32字节密钥
UPLOAD_DIR=./data/uploads
```

`mysql` 使用默认的 MySQL 数据源和 `db/migration` 迁移。已有 V1/V2 迁移文件未修改，新增 V3 补齐学校、订单快照、售后和图片归属。H2 使用独立的 `db/local-migration` 脚本。两种数据库的数据目录各自独立，切换配置不会自动搬迁数据。

## 接口

接口成功格式为 `{"code":0,"message":"success","data":...}`。业务失败同时返回相应 HTTP 状态码。私有接口使用 `Authorization: Bearer <token>`。

| 接口 | 用途 |
| --- | --- |
| POST /api/auth/login | 学校、校区、姓名、学号登录 |
| GET /api/auth/me | 当前资料 |
| PUT /api/auth/me | 修改资料及学校校区 |
| GET /api/schools | 学校和校区选项，包含已录入的自定义学校 |
| GET /api/categories | 商品分类 |
| GET /api/products | 按 school、campus、keyword、categoryId 搜索，支持 page、size、sort |
| GET /api/products/{id} | 商品详情 |
| POST /api/uploads | 上传照片，multipart 参数 file |
| POST /api/products | 发布商品及图片 URL |
| PUT /api/products/{id} | 修改本人商品与库存 |
| PUT /api/products/{id}/status | ON_SALE / OFF_SHELF |
| DELETE /api/products/{id} | 删除本人商品 |
| GET /api/inventory | 本人库存，支持 status |
| GET /api/favorites | 本人收藏 |
| POST /api/favorites/{id} | 收藏，重复请求不会重复插入 |
| DELETE /api/favorites/{id} | 取消收藏 |
| GET /api/cart | 购物车 |
| POST /api/cart | 添加商品 |
| PUT /api/cart/{id} | 修改数量 |
| DELETE /api/cart/{id} | 移除购物车项 |
| POST /api/orders | 按 cartItemIds 下单，按卖家拆单 |
| GET /api/orders | 本人订单，role=buyer/seller，status=all/ready/done/refund |
| GET /api/orders/{id} | 交易双方可查看详情 |
| POST /api/orders/{id}/remind | 买家记录取货提醒，卖家订单可查看 |
| POST /api/orders/{id}/complete | 买家确认取货 |
| POST /api/orders/{id}/cancel | 取消并归还库存 |
| POST /api/orders/{id}/refund | 买家提交售后，JSON reason |
| POST /api/orders/{id}/refund/approve | 卖家同意售后并归还库存 |
| POST /api/orders/{id}/refund/reject | 卖家拒绝售后，恢复原状态 |
| GET /api/conversations | 本人买卖咨询与客服会话，含未读数 |
| POST /api/conversations | 打开或复用会话，kind=MERCHANT/SUPPORT，商品咨询需 productId |
| GET /api/conversations/{id}/messages | 双方消息与已读记录，after 游标增量获取，单次最多 200 条 |
| POST /api/conversations/{id}/messages | 发送 content；客服支持关联本人 orderId |
| POST /api/conversations/{id}/tickets | 提交 reason 保存未解决问题，返回问题编号 |

商品照片仅接受本人上传的图片 URL，最多 6 张。上传接口校验图片内容和大小，转换后保存到服务器。前端可选 JPG、PNG、WebP，处理为 JPEG 后再上传。

订单创建后为待取货，确认取货后计入销量。取消和同意售后通过事务归还库存，重复请求不会重复归还。商品名称、图片、价格、成色和地点使用下单时快照。

## 当前业务边界

商品咨询按商品和买家独立建会话，只有买卖双方能访问，卖家在消息中心回复；前端每 5 秒同步消息，无需刷新。示例卖家无人值守，不会自动伪造回复。聊天与未读状态保存在数据库。

虚拟客服支持 DeepSeek 问答和本地规则知识库。需要人工协助时，在客服会话提交工单。工单有待处理、处理中、已结单三种状态。人工处理期间，在原会话发送的补充说明会归入工单。工作人员的回复和结单结果会回到同一个会话。

## 在 IDEA 启用 DeepSeek 客服

1. 打开 **Run → Edit Configurations**，选择运行 `CampusMarketApplication` 的 Spring Boot 或 Application 配置。
2. 打开 **Environment variables**，新增 `DEEPSEEK_API_KEY`，值填 DeepSeek 平台颁发的 API 密钥。运行配置保持 **Store as project file** 未勾选。
3. 点击 **Apply** 后重启后端。在网页打开「虚拟客服」的普通会话，保持「不关联订单」，发送「照片老是传不上去，能按步骤帮我排查吗？」。模型成功回复时，消息显示「虚拟客服 · DeepSeek」。

如果在 DeepSeek Harness 中填写的是 DeepSeek 官方 API 密钥，可在这里使用同一个密钥。后端直接请求 DeepSeek 的 Chat Completions 接口。默认地址为 `https://api.deepseek.com`，模型为 `deepseek-flash`，客服使用非思考模式。需要使用其他 DeepSeek 模型或服务地址时，在同一处设置 `DEEPSEEK_MODEL` 或 `DEEPSEEK_BASE_URL`。

普通咨询可能把当前问题和同一会话最多三条既有模型回答交给 DeepSeek，常见的邮箱和连续长数字会在发送前遮盖。商品专属咨询、订单相关问答、站内买卖聊天和人工工单使用站内数据。未配置密钥、请求超时、限流或模型无可用答复时切回规则问答。模型提供参考操作步骤，订单、售后审批等操作仍由交易双方在平台办理。

密钥保存在本机 IDEA 环境变量中。Docker 部署时可填项目根目录的本地 `.env`。Git 忽略本地 `.env`、IDE 配置及数据目录。仓库可提交 `.env.example`，其中密钥占位项为空。

## 人工客服工作台

在 IDEA 的后端运行配置中设置环境变量 `APP_STAFF_PASSWORD`，用至少 16 个字符且不超过 72 字节的独立密码。可通过 `APP_STAFF_USERNAME` 修改账号名，默认 `support`。重启后，在前端地址末尾加 `?page=staff`，使用这组凭据登录。请不要把密码写进代码或共享的运行配置。

工作台使用独立账号，学生登录令牌不能访问工单管理接口。未配置工作人员凭据时，学生仍可提交工单，工作台登录保持关闭。如果将工作台开放给其他电脑，请先在部署环境启用 HTTPS。工作人员可以在工单内查看提交的问题和补充资料，不会看到提交人的其他会话。

学校、姓名、学号登录仍为校方对接前的账号模式，没有校方身份验证。支付和退款金额用于记录线下交易，未接入支付宝、微信支付或实际资金退款。取货提醒保存在订单中，未发送短信或推送。Redis、RabbitMQ 和分布式部署未接入。

## 验证

```powershell
.\mvnw.cmd test
.\mvnw.cmd package
```

集成测试覆盖认证、同学号不同学校、校区保存、照片、权限、学校筛选、收藏幂等、上下架、订单详情、售后、库存回滚、最后一件商品并发下单、双方聊天、未读和已读、会话隔离、客服商品信息与订单权限、问题记录保存。
