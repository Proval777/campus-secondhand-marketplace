# 拾光集校内试用部署

这一套配置用 Nginx 统一提供网页、接口和照片访问，后端及 H2 数据库留在 Docker 内。默认仅本机可访问。试用环境的数据库是新建的，本机原有演示数据继续由原来的 Java 服务使用。

## 准备试用名单

准备 Docker Engine 与 Compose 插件。在项目根目录用 PowerShell 7 执行：

```powershell
Copy-Item .env.example .env
./deploy/new-invitations.ps1 -Participants ./deploy/roster.example.csv
```

示例 CSV 只用于本机试跑。实际试用时，把 -Participants 改为由管理员核对过的名单。列名是 `school,campus,name,studentId`，学号要作为文本保存，以免前导零丢失。

脚本会在 `deploy/private` 内生成两份文件。把 `roster.json` 留给服务端，它包含访问码的校验值。管理员从 `invitations.csv` 逐人发放本人访问码，切勿把整张表发给群组或放到网页目录。脚本默认拒绝覆盖现有名单和访问码。

在 `.env` 填写 `JWT_SECRET`。用下面的命令生成独立随机值，复制其中一行字串作为密钥。

```powershell
[Convert]::ToHexString([Security.Cryptography.RandomNumberGenerator]::GetBytes(32))
```

需要人工客服时，再在 `.env` 设置独立的 `APP_STAFF_PASSWORD`（至少 16 个字符且不超过 72 字节）。默认账号为 `support`。建议用密码管理器保存，`.env` 和 `deploy/private` 不应纳入版本控制。

在 Linux 主机上，保护 `deploy/private` 目录及含明文访问码的 CSV。Compose 需要读取 `roster.json`，其运行账号和容器用户 UID 10001 须能读取被挂载的文件。

## 启动与验收

```powershell
docker compose up -d --build
docker compose ps
Invoke-RestMethod http://127.0.0.1:8088/api/auth/config
```

确认返回 `accessCodeRequired: true`。打开 [试用市集](http://127.0.0.1:8088/) 或 [人工客服工作台](http://127.0.0.1:8088/?page=staff)。

1. 选两个名单内测试账号，先检查错误码无法登录，再使用各自的访问码登录。
2. 用一件测试商品走完发布、联系卖家、下单、约见和确认取货。
3. 在学生端提交人工工单，通过客服工作台回复并结单，回到学生端核对状态。
4. 重启部署，核对商品、图片、订单和工单仍能打开。

名单里的姓名、学校和校区在试用期间由管理员维护。变更名单后执行 `docker compose up -d --force-recreate backend`。轮换 JWT 密钥会让旧会话失效。Docker 默认只监听回环地址。如需让试用人员从校内其他设备访问，请由管理方为该入口配置 HTTPS，并按部署地址填写 `APP_WEB_ORIGIN`，例如 `https://market.example.edu.cn`。访问码只用于有管理员名单的小范围试用。学校统一认证仍需对接学校身份平台。

## 备份和恢复

```powershell
./deploy/backup.ps1
```

备份暂时停止后端，让 H2 完成写入，然后打包数据卷里的数据库和上传照片、输出 SHA-256 校验值，并重新启动后端。可另外把 `deploy/private/roster.json` 与 `.env` 安全备份，分别保管、限制访问。

恢复时用新的数据卷试跑，避免覆盖当前数据。以下示例假设归档文件是 `C:\campus-backup\campus-data.tar.gz`：

```powershell
$backupDir = (Resolve-Path 'C:\campus-backup').Path
docker compose -p campus-restore run --rm --no-deps --user 0 --volume "${backupDir}:/backup:ro" --entrypoint /bin/sh backend -ec 'test -z "$(ls -A /var/lib/campus)" && tar -xzf /backup/campus-data.tar.gz -C /var/lib/campus && chown -R 10001:10001 /var/lib/campus'
$env:MARKET_PORT = '8089'
docker compose -p campus-restore up -d
Remove-Item Env:MARKET_PORT
```

通过 [恢复验证入口](http://127.0.0.1:8089/) 核对数据。日常停止服务只需 `docker compose down`，数据卷会保留。

## 自动验收

使用 Docker Desktop 启动引擎后，在项目根目录运行下方命令。没有把 Docker 加入 PATH 时，可追加 `-DockerPath` 并传入 `docker.exe` 的绝对路径。

```powershell
./deploy/test-pilot.ps1
```

脚本生成两个测试账号，用独立的 Docker 项目、数据卷和本机端口 18088、18089 验证网页、访问码、上传、订单、面交、客服结单、服务重启和备份恢复。端口占用时可传入 `-Port` 与 `-RestorePort`。结束后脚本移除这次测试的容器和数据卷，验收归档保留在 `backups` 下。

