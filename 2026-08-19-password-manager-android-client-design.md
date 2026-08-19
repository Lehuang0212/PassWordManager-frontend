# 密码管理器 Android 客户端设计文档

- 日期：2026-08-19
- 状态：已与需求方确认，交由前端实现（GPT-5.6）
- 后端已上线：`http://8.152.223.204:8080`（公网 HTTP，无域名）

## 1. 概述

为已上线的零知识密码管理器后端开发 Android 客户端。核心原则：

- **零知识**：密码库在设备端加密，服务器只存密文，永远接触不到明文。
- **本地优先**：密码库加解密、增删改查全在本地；云端仅做密文同步。
- **个人自用**：单用户、低并发、无域名（公网 IP + HTTP）。

## 2. 技术栈

| 层 | 技术 |
|---|---|
| 语言 | Kotlin |
| UI | Jetpack Compose（Material 3） |
| 网络 | Retrofit + OkHttp |
| JSON | kotlinx.serialization |
| KDF | Argon2id（第三方库） |
| 加密 | AES-256-GCM（`javax.crypto`，Android 内置） |
| 指纹 | BiometricPrompt + Android Keystore |
| 本地存储 | 文件（app 私有目录）+ SharedPreferences |

## 3. 总体架构（分层）

```
ui/      Compose 界面（登录、解锁、列表、详情、编辑、归档、设置）
model/   数据类（Entry、VaultEnvelope、Vault 等）
data/
  crypto/   加密：Argon2id 派生、AES-GCM 加解密、envelope 编解码
  net/      Retrofit 接口 + API 客户端
  store/    本地存储：blob 文件、token、元数据
  repo/     VaultRepository：把 crypto/net/store 串起来
```

依赖方向：`ui → repo → (crypto / net / store) → model`。

## 4. 安全设计（零知识）

### 4.1 密钥层级

1. 主密码 → Argon2id（随机盐 + 固定参数）→ **vault key**（32 字节）。
2. vault key → AES-256-GCM（随机 nonce）→ 加密整库。
3. 指纹解锁：vault key 用 Android Keystore 的密钥包裹后存本地；`BiometricPrompt` 授权调用。
4. 主密码**绝不上传、绝不落盘**；只「设置/修改」，不提供「查看」。忘记主密码 = 数据不可恢复。

### 4.2 与账号密码的关系

- **账号密码**：登录服务器用，服务器存 Argon2id 哈希（后端已实现）。
- **主密码**：解密 vault 用，服务器完全不知道。
- 两者独立，可设相同值但职责不同。

### 4.3 vault envelope（密文信封，精确格式）

服务器 `vaults.blob` 存的是**原始字节**；客户端通过 `PUT /api/vault` 上传时，把信封 JSON **序列化为 UTF-8 字节后 base64 编码**放进 `blob` 字段。

信封 JSON 结构（版本号 `version` 用于未来演进）：

```json
{
  "version": 1,
  "kdf": {
    "algorithm": "argon2id",
    "salt": "<16 字节随机盐的 base64>",
    "time": 3,
    "memory": 65536,
    "parallelism": 4,
    "key_len": 32
  },
  "cipher": {
    "algorithm": "aes-256-gcm",
    "nonce": "<12 字节随机 nonce 的 base64>",
    "ciphertext": "<AES-256-GCM 密文（含 16 字节 GCM tag）的 base64>"
  }
}
```

要点：
- `kdf.salt`：**每个 vault 一个盐**，在"设置主密码"时随机生成，之后不变；只有"修改主密码"时才重新生成新盐并重加密整库。
- `kdf` 参数固定：`time=3, memory=65536(64MB), parallelism=4, key_len=32`。
- `cipher.nonce`：**每次加密都重新随机生成**（12 字节），绝不重用。
- AES-GCM 用 `javax.crypto` 的 `AES/GCM/NoPadding`，tag 长度 128 位（16 字节），tag 由该 API 自动附加在密文末尾。

### 4.4 明文库结构（仅存在于内存，解密后得到）

```json
{
  "version": 1,
  "entries": [
    {
      "id": "<uuid>",
      "title": "平台名称",
      "username": "账号",
      "password": "密码",
      "verify_phone": "验证手机",
      "verify_email": "验证邮箱",
      "notes": "备注",
      "category": "分类",
      "archived": false,
      "created_at": "<RFC3339>",
      "updated_at": "<RFC3339>"
    }
  ]
}
```

字段说明：
- `verify_phone` / `verify_email` / `notes` / `category` 可为空字符串。
- `archived`：软删除标记。`true` 的条目不进主列表，进归档页。
- 字段可空、可扩展；未知字段应被忽略（向后兼容）。

## 5. 本地存储

| 存储 | 内容 | 位置 |
|---|---|---|
| `vault.bin` | 加密后的信封（序列化字节） | `context.filesDir` |
| token | 登录返回的 token | SharedPreferences |
| 服务器地址 | `http://8.152.223.204:8080` | SharedPreferences（可配置） |
| 已登录用户名 | 用于展示/下次自动填 | SharedPreferences |
| 指纹解锁开关 | 布尔 | SharedPreferences |
| 本地 `base_version` + `dirty` 标记 | 同步用 | SharedPreferences |

注意：本地**不使用 Room/SQLite**——整库加密成一个 blob，解锁后条目在内存中操作。

## 6. 网络层（API 契约，精确对接后端）

Base URL：`http://8.152.223.204:8080`（可在设置里改）。

所有需要鉴权的请求带 Header：`Authorization: Bearer <token>`。
所有错误响应为 JSON：`{"error": "..."}`。

| 方法 & 路径 | 请求体 | 成功响应 | 关键错误码 |
|---|---|---|---|
| `POST /api/register` | `{"username","password"}` | 201 `{"status":"created"}` | 400 / 409 |
| `POST /api/login` | `{"username","password"}` | 200 `{"token":"..."}` | 401 |
| `GET /api/vault` | — | 200 `{"blob","version","updated_at"}` | 404（首次）/ 401 |
| `PUT /api/vault` | `{"blob","base_version"}` | 200 `{"version":N}` | 409（带 `current_version`）/ 400 / 401 |
| `PUT /api/account/password` | `{"old_password","new_password","confirm_password"}` | 200 `{"status":"..."}` | 401 / 400 |
| `POST /api/logout` | — | 200 `{"status":"logged out"}` | 401 |

重要细节：
- `PUT /api/vault` 成功时 `version` 会 +1；`base_version` 必须是客户端上次看到的 version。
- 收到 `409` 时响应含 `current_version`，客户端据此做冲突处理。
- 改密码成功后服务器会撤销全部 session，客户端需**跳回登录页**。

## 7. 同步与冲突处理

- 本地维护：`base_version`（当前本地 blob 对应的云端版本）+ `dirty`（有未同步改动）。
- 启动同步（登录后）：若 `dirty` → `PUT`；否则 → `GET`，若云端 `version` ≠ 本地 `base_version` → 拉取解密覆盖本地。
- `409` 冲突：提示用户二选一——「覆盖云端（保留本地）/ 拉取云端（覆盖本地）」，个人项目不做字段级合并。
- 离线：本地照常操作并标记 `dirty`，恢复网络后重试。

## 8. 界面与交互（iOS 风格）

### 8.1 设计基调

- **iOS 风格**：大标题、圆角卡片、底部 Tab 或分段控件、SF 风格图标、无边框列表分组、克制的阴影、`1pt` 细分割线。
- **简约**：减少层级与文案，一屏一个主任务，弱化次要信息。
- **动效流畅**：列表增删/归档用 `animateItem`、页面切换用共享元素或平滑过渡、解锁成功淡入、按钮按压缩放反馈；避免突兀跳变。
- **配色**：由前端实现方（GPT-5.6）自行决定，要求符合密码管理器专业、可信的观感，建议支持浅色/深色模式。

### 8.2 屏幕清单

1. **登录/注册页**：账号密码登录；切到注册。
2. **解锁页**：主密码或指纹解锁（首次登录后进入）。
3. **首次设置页**：设置主密码（输入两次）、可选开启指纹。
4. **主列表页**：平台条目列表（只显示未归档），顶部搜索框，分类筛选。
5. **条目详情页**：点击列表项后**先验证指纹/主密码**再显示账号/密码/验证手机/邮箱/备注；提供复制字段、编辑。
6. **添加/编辑页**：平台名称、账号、密码、验证手机、验证邮箱、备注、分类。
7. **归档页**：已归档条目列表；可「恢复」或「彻底删除」（彻底删除需二次确认）。
8. **我的/设置页**：修改主密码、修改账号密码、服务器地址、同步状态、注销、关于。

### 8.3 关键交互规则

- 主列表**没有删除按钮**，只有「归档」。
- 查看条目敏感信息需**再次验证**（指纹或主密码）。
- 彻底删除有二次确认，且不可恢复。

## 9. 错误处理

- `401` token 失效/过期 → 清 token，跳登录页。
- `404` GET vault → 首次同步，上传本地空库（`base_version=0`）。
- `409` → 二选一冲突处理。
- 网络错误 → 本地优先，静默标记 `dirty` 待重试。
- 解密失败（主密码错误）→ 提示"主密码错误"，不让进入。

## 10. 非目标（v1 不做）

- 密码生成器、加密导出/备份、Android Autofill、账号密码找回流程。
- 云端条目级合并、多用户协作。

## 11. 交付要点（给前端实现）

1. 严格按 §4.3/§4.4 的 envelope 与明文库 JSON 结构实现编解码；字段名与大小写必须一致。
2. 严格按 §6 的 API 契约对接，不要臆造接口或改字段名。
3. 遵守 §8 的 iOS 风格与交互规则（归档/彻底删除/查看需二次验证）。
4. 加密用 `javax.crypto`（AES/GCM/NoPadding + `GCMParameterSpec`），Argon2id 用成熟第三方库，参数按 §4.3。
5. 全程不落主密码明文、不上传主密码；服务器地址与 token 用 SharedPreferences 存储。
