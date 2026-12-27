# 拾光集前端

Vue 3 + Vite 校园闲置交易前端，已接入相邻 `校园闲置后端/java333` 的 Spring Boot 接口。

## 运行

先在 IDEA 启动 `CampusMarketApplication`，再运行：

```powershell
npm install
npm run dev
```

电脑访问 http://localhost:5173 。Vite 开发服务会把接口和图片请求转发到本机 Spring Boot 的 8080 端口。手机和电脑接入同一局域网后，在手机浏览器将地址中的 `localhost` 换成电脑的局域网 IPv4 地址，端口仍为 5173。进入市集后，按电脑端的方式选择学校和校区，填写姓名及学号。

如需自定义后端地址，复制 `.env.example` 为 `.env`，取消 `VITE_API_BASE_URL` 的注释并修改地址，然后重启 Vite 或重新构建。

```powershell
npm run build
npm run preview
```

电脑上可用 Live Server 打开 `dist/index.html`，静态构建默认连接本机 8080 端口。

## 已对接的功能

- 独立首页、交易指南、学校与校区选择和自定义学校。
- 学校、校区、姓名、学号登录，JWT 会话恢复与资料保存。
- 商品搜索、分类、排序、详情、最多 6 张照片上传与预览。
- 发布、上下架、库存状态筛选和本人库存统计。
- 收藏与购物车数量保存，下单按卖家拆分订单。
- 买家与卖家订单、状态筛选、详情、取货提醒记录、确认取货、取消。
- 买家售后申请及卖家同意或拒绝，订单状态自动更新。

页面展示后端数据，新数据库为空，需要先发布商品。此前的浏览器演示数据不会自动导入。商品、照片、订单和资料由后端持久保存。

`src/api.js` 封装网络请求，`src/marketAdapters.js` 将服务端数据转换为页面字段。网站摄影素材来自 [Unsplash](https://unsplash.com/license)，商品实拍由发布者上传。
