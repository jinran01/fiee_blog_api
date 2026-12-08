# 第三方登录解耦与本地账号密码设置接口文档

## 1. 变更总览

1. **QQ / GitHub 第三方登录解耦**：后端已拆分 `tb_user_oauth` 绑定表，不再将超长 `openId` / 数字 `githubId` 写入 `tb_user.username`。新用户首次登录自动生成简短友好的默认用户名（如 `qq_a1b2c3` 或 GitHub 登录名），登录接口返回结构不变，但 `data.username` 现为友好用户名。
2. **普通登录支持邮箱**：`POST /api/v1/sys/login` 现同时支持 **用户名 或 已绑定邮箱** 登录。
3. **个人资料新增 `hasPassword` 字段**：`GET /api/v1/sys/user/profile` 新增布尔值 `hasPassword`，用于区分第三方快捷登录用户是否已设置过本地密码。
4. **新增首次设置登录凭证接口**：`POST /api/v1/sys/user/profile/credentials`，供 `hasPassword === false` 的第三方用户免原密码一次性设置自定义用户名（可选）和登录密码。

---

## 2. 接口详情

### 2.1 用户名 / 邮箱 + 密码登录（原接口升级）

- **Method**：`POST`
- **URL**：`/api/v1/sys/login`
- **鉴权**：无需登录
- **请求体（JSON）**：

```json
{
  "username": "fiee_new 或 xxx@qq.com",
  "password": "yourPassword123"
}
```

- **前端提示调整**：登录输入框 placeholder 改为「请输入用户名或已绑定邮箱」。
- **第三方未设密拦截响应**：

```json
{
  "code": 400,
  "message": "该账号尚未设置登录密码，请先使用 QQ/GitHub 登录并在个人中心设置密码",
  "data": null
}
```

---

### 2.2 获取当前用户个人资料（新增 `hasPassword` 字段）

- **Method**：`GET`
- **URL**：`/api/v1/sys/user/profile`
- **请求头**：`Authorization: <token>`
- **响应示例**：

```json
{
  "code": 200,
  "message": "操作成功",
  "data": {
    "id": 41,
    "username": "qq_8a3f92",
    "nickname": "Fiee",
    "phone": "",
    "email": "xxx@qq.com",
    "avatar": "https://...",
    "roleName": ["用户"],
    "createTime": "2026-07-17 02:09:27",
    "hasPassword": false
  }
}
```

| 字段名 | 类型 | 说明 |
| :--- | :--- | :--- |
| `hasPassword` | `Boolean` | `false`：第三方快捷登录用户，尚未设置本地密码（可免原密码设置密码并顺便修改用户名）；`true`：已设置本地密码，走原修改密码流程 |

---

### 2.3 第三方用户首次设置登录账号与初始密码（新增接口）

- **Method**：`POST`
- **URL**：`/api/v1/sys/user/profile/credentials`
- **请求头**：`Authorization: <token>`
- **限流**：60 秒内最多 5 次
- **请求体（JSON）**：

```json
{
  "username": "fiee_2026",
  "newPassword": "yourPassword123"
}
```

| 字段名 | 类型 | 必填 | 校验规则与说明 |
| :--- | :--- | :--- | :--- |
| `username` | `String` | 否 | 可选；若填写须匹配 `^[a-zA-Z0-9_-]{4,32}$`（4~32 位字母/数字/下划线/短横线）且全站唯一；不传或传空字符串 `""` 则保留当前用户名 |
| `newPassword` | `String` | **是** | 长度 `6 ~ 20` 位 |

- **成功响应**：

```json
{
  "code": 200,
  "message": "操作成功",
  "data": null
}
```

> 注：首次设置密码成功后**不会**强制踢下线，当前会话保持有效；前端重新拉取 `/api/v1/sys/user/profile` 刷新 `username` 和 `hasPassword = true` 即可。

- **常见失败响应**：
  - `code: 400`：`"当前账号已设置登录密码，请使用「修改密码」功能"`
  - `code: 400`：`"该用户名 \"xxx\" 已被占用，请换一个"`
  - `code: 400`：参数格式校验失败（用户名格式或密码长度不合法）
  - `code: 429`：请求过于频繁

---

## 3. 前端 Axios 封装示例

```js
// 获取当前用户个人资料（含 hasPassword）
export const getUserProfileAPI = () =>
  request.get('/api/v1/sys/user/profile')

// 第三方用户首次设置登录账号与初始密码
export const setupInitialCredentialsAPI = (data) =>
  request.post('/api/v1/sys/user/profile/credentials', data)
```

---

## 4. 前端交互建议

### 4.1 个人中心密码卡片按 `hasPassword` 分支渲染

- **`hasPassword === false`（未设密码）**：
  1. 顶部提示：*「您当前通过第三方快捷登录，设置登录账号和密码后，也可直接使用用户名/邮箱 + 密码登录」*；
  2. 表单字段：
     - **登录用户名**（可编辑，默认回填当前 `username`，提示：4~32 位字母/数字/下划线/短横线，仅首次设密时可修改）；
     - **设置登录密码**（6~20 位）；
     - **确认密码**（前端校验两次输入一致）；
  3. 提交调用 `POST /api/v1/sys/user/profile/credentials`，成功后提示「设置成功」，重新调用 `GET /api/v1/sys/user/profile` 刷新资料与本地缓存（`hasPassword` 自动变为 `true`，切换为常规修改密码视图）。

- **`hasPassword === true`（已设密码）**：
  - 维持原有「原密码 + 新密码 + 确认密码」表单，调用 `POST /api/v1/sys/user/profile/password`（修改成功后自动退出重新登录）。

### 4.2 老 QQ / GitHub 用户迁移体验

- 存量 QQ / GitHub 用户迁移后 `hasPassword` 默认为 `false`，进入个人中心即可看到首次设密引导，可将原本 32 位长的 `openId` 用户名修改为易记用户名并设置密码；
- 修改 `username` 后，**原 QQ / GitHub 一键登录仍精准绑定同一账号，不会丢失任何历史文章、评论或收藏数据**。
