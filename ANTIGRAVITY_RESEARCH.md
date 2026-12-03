# Antigravity Gemini 四窗口修复源码调研

调研日期：2026-12-03。本文区分官方接口契约、项目维护者的真实账号验证声明和模拟测试；本次调研没有读取用户凭证、调用已认证的 Google 接口或运行真实 `agy` 登录会话。

## 本次实际接入与验证

- 已将 QuotaBar 的版本化额度汇总请求与已知桶选择逻辑适配进 `AntigravityApiClient.kt`、`AntigravityUsageParser.kt`。汇总请求使用 `antigravity/cli/1.5.22`，仍查询 `daily-cloudcode-pa`；不引入电脑 CLI 进程，不复制无前缀主机回退，不引入额外运行时依赖。
- 已移除上一版 `retrieveUserQuota` Gemini 逐模型补齐。缺少 Gemini 5 小时／周窗口的已知部分汇总会触发结构异常，交由原有缓存流程保留上一份数据，不把模型可用性标成这两个共享窗口。
- QuotaBar 的完整 MIT 许可与版权已放入 APK 的 `assets/licenses/quotabar.txt`，固定源码与改编范围记录在 `assets/licenses/reference-projects-source.txt`。
- 本仓库回归使用受控 HTTP 服务复现“旧客户端身份返回 HTTP 200、仅有第三方桶；新版本身份返回四个真实窗口”的上游响应差异。修改前测试失败，修改后窗口 ID、时长、百分比、订阅名和请求次数检查通过；还覆盖禁用／重复桶、部分汇总、限流、授权异常和重定向。
- 最终网络层单测 **123 项通过，0 失败／错误**；Debug APK 构建、网络模块与应用静态检查通过。这里的 HTTP 响应是测试数据，不能代替用户真实账号在 Android 上的在线验证。

## 结论

1. **确有已经发布、恢复 Gemini 与 Claude/GPT 的 5 小时／每周额度的项目。** TokenTracker v1.5.38 改读官方 CLI status line，v1.5.40 增加自动执行官方 `agy usage --json`。维护者分别报告已在 macOS 上验证四个窗口；这是四窗口来源修复，不能与只读取逐模型剩余额度混为一谈。[维护者验证记录](https://github.com/xiufengsun/TokenTracker/issues/1210#issuecomment-7351467758)、[v1.5.40 验证记录](https://github.com/xiufengsun/TokenTracker/issues/1210#issuecomment-7367795802)
2. **TokenTracker 这两版不是可直接复制到 Android 的 HTTP 修复。** 它们删除了此前的 Antigravity OAuth／私有 RPC 额度轮询，读取的是已登录的本机官方 CLI 或它生成的本地快照。[移除旧轮询的提交](https://github.com/xiufengsun/TokenTracker/commit/8b03d1b70597113b4585f1af4a1f0814f09d8ec8)、[v1.5.40 读取器](https://github.com/xiufengsun/TokenTracker/blob/0fbecdeb288064ad5828f90af75304821106f421/src/lib/antigravity-cli-limits.js)
3. **已找到可以直接移植的 MIT HTTP 修复来源。** QuotaBar 在相同凭证下对比未版本化／旧版本身份与 `antigravity/cli/1.5.0`，记录后者恢复 `gemini-5h`、`gemini-weekly` 与原来的第三方桶；其实现直接 POST 汇总接口，无需启动 `agy`。atic 也在源码中记录 `antigravity/cli/1.5.8` 于 2026-11-30 恢复两组窗口。这两条证据比逐模型额度补查更符合知余的四窗口需求。[QuotaBar 实现](https://github.com/tverma101/QuotaBar/blob/c54b4d8d59cf3d126913af97d955a56338051394/windows/plugins/antigravity-cli/plugin.js#L490-L509)、[QuotaBar 对照记录](https://github.com/tverma101/QuotaBar/blob/c54b4d8d59cf3d126913af97d955a56338051394/windows/docs/DECISIONS.md)、[atic 实测说明](https://github.com/chrx3/atic/blob/28cfd65b768da0ecc2de8f37efee63eaf97991f3/apps/atic/src/quota/antigravity_usage.rs#L37-L53)
4. **主机和版本要一并核对。** AIExpedite 的公开提交报告在 2026-12-02 进行实测：同一 `daily-cloudcode-pa.googleapis.com` 主机会根据 User-Agent 中的客户端版本返回不同分组；旧版本仅有 Claude/GPT，较新版本包含 Gemini，且有非满额的 Gemini weekly 真实读数。spring-mouse 的 MIT 提交则统一当前 Hub 客户端身份、查询主机和项目上下文，使用共享额度分组。不能因为 TokenTracker 选择 CLI 就断言不存在 Android 可用的 HTTP 修复。[AIExpedite 实测声明](https://github.com/AIExpedite/aiexpedite-local-terminal/commit/5180b7dd9ef98ee16179d99e53e9b6943ac07939)、[spring-mouse 修复](https://github.com/choarkinphe/spring-mouse/commit/2aa64b3115ce7b2e2cb544e2ac7e6b3396f77033)

## 固定版本与许可

| 项目 | 固定版本／提交 | 本次核对范围 | 复制许可 |
| --- | --- | --- | --- |
| TokenTracker | v1.5.38，`cdc1ebb26aba410ef3ed086767c576ab0159bcdc` | status line 采集器、接入说明、移除旧请求的提交 | [MIT](https://github.com/xiufengsun/TokenTracker/blob/cdc1ebb26aba410ef3ed086767c576ab0159bcdc/LICENSE) |
| TokenTracker | v1.5.40，`0fbecdeb288064ad5828f90af75304821106f421` | CLI 自动读取器、status line 归一化、回归测试、发布说明 | [MIT](https://github.com/xiufengsun/TokenTracker/blob/0fbecdeb288064ad5828f90af75304821106f421/LICENSE) |
| magpie-community/plugins | `62795ac5c4d417d7b918100fb0419535863566ba` | `packages/agy-cli/usage.mjs`，CLI 命令、响应解析、版本选择 | [agy-cli 包为 MIT](https://github.com/magpie-community/plugins/blob/62795ac5c4d417d7b918100fb0419535863566ba/packages/agy-cli/LICENSE) |
| QuotaBar | `c54b4d8d59cf3d126913af97d955a56338051394` | Windows Antigravity CLI 插件中的 HTTP 汇总请求；同凭证／不同身份的真实探测记录 | [MIT，Copyright 2026 Robin Ebers](https://github.com/tverma101/QuotaBar/blob/c54b4d8d59cf3d126913af97d955a56338051394/LICENSE) |
| atic | `28cfd65b768da0ecc2de8f37efee63eaf97991f3` | `antigravity_usage.rs` 的 daily 汇总地址、专用 CLI User-Agent、2026-11-30 实测注释 | 本次用作独立协议行为佐证，不直接复制实现 |
| ShareCodex | `d0310ab771ee1a1779d33d9fcf38b24e135f7f25` | `/usage` 读取实现、真实返回样例的解析测试 | 根 `LICENSE` 未找到，GitHub 许可元数据为 null；本次未确认复制许可，不作为直接代码导入来源 |
| spring-mouse | `2aa64b3115ce7b2e2cb544e2ac7e6b3396f77033` | 本次核对提交说明、许可；HTTP 实现由主调研继续细查 | [MIT](https://github.com/choarkinphe/spring-mouse/blob/2aa64b3115ce7b2e2cb544e2ac7e6b3396f77033/LICENSE) |
| AIExpedite local terminal | `5180b7dd9ef98ee16179d99e53e9b6943ac07939` | 仅以公开提交说明作为协议行为线索，不复制实现 | [专有许可](https://github.com/AIExpedite/aiexpedite-local-terminal/blob/5180b7dd9ef98ee16179d99e53e9b6943ac07939/LICENSE)，禁止未经书面授权的使用、复制和修改 |

## TokenTracker 的实际修复链

### v1.5.38：官方 status line 快照

用户在官方 CLI 的 `~/.gemini/antigravity-cli/settings.json` 中配置 `statusLine.command`。官方 CLI 在状态变化时把 JSON 传给采集器标准输入；采集器只保存支持的额度字段，写入独立的 `antigravity-statusline-quota.json`，不复用旧 OAuth 查询缓存。[版本化设置说明](https://github.com/xiufengsun/TokenTracker/blob/cdc1ebb26aba410ef3ed086767c576ab0159bcdc/docs/antigravity-limits.md)、[采集器源码](https://github.com/xiufengsun/TokenTracker/blob/cdc1ebb26aba410ef3ed086767c576ab0159bcdc/src/lib/antigravity-statusline.js)

Google 的 status line 文档确认，负载包含 `product: antigravity` 与按 bucket ID 索引的 `quota`，支持 `remaining_fraction`／`remaining_amount`、`reset_time`、`reset_in_seconds` 和 `disabled`。同一负载还含会话标题、路径、邮箱等元数据；额度采集不需要保留整份负载。[官方 status line 协议](https://antigravity.google/docs/cli/statusline/#available-json-fields)

### v1.5.40：自动执行官方 CLI

读取器首先尝试可用的新鲜快照；没有可用快照或用户要求强制刷新时，再查找本机 `agy`。macOS／Linux 首选 `~/.local/bin/agy`，Windows 首选 `%LOCALAPPDATA%/agy/bin/agy.exe`，然后检查绝对 PATH 目录。[读取器源码](https://github.com/xiufengsun/TokenTracker/blob/0fbecdeb288064ad5828f90af75304821106f421/src/lib/antigravity-cli-limits.js)

它先运行 `agy usage --help`，用帮助文本确认 `usage` 是子命令，再运行 `agy usage --json`；两个进程的超时分别为 2 秒和 12 秒，输出上限 128 KiB，禁用 shell，支持取消进程组。这样可避免旧 CLI 将未知位置参数当作普通模型提示词。TokenTracker 自己不在这条路径上发送 Google 额度 HTTP 请求。[读取器源码](https://github.com/xiufengsun/TokenTracker/blob/0fbecdeb288064ad5828f90af75304821106f421/src/lib/antigravity-cli-limits.js)

官方 `agy` **1.5.22** 新增 `usage` 子命令，支持 `--json` 以及 `--output-format json`，等效于原先只读的 `agy -p /usage`，且不启动对话。较旧的 `-p /usage` 只读支持可追溯至官方 1.1.11 更新说明；TokenTracker v1.5.40 选择验证子命令后使用新形式。[官方 1.5.22 发布说明](https://github.com/google-antigravity/antigravity-cli/releases/tag/1.5.22)、[TokenTracker v1.5.40 指引](https://github.com/xiufengsun/TokenTracker/blob/0fbecdeb288064ad5828f90af75304821106f421/docs/antigravity-limits.md)

### 四窗口字段有明确来源

CLI JSON 读取 `status == SUCCESS`、`command.name == usage`、`command.data.groups[].buckets[]`，每个 bucket 用 `id` 指定窗口。status line 则直接读取 `payload.quota[id]`。两者最后都使用同一个归一化函数。[CLI JSON 解析](https://github.com/xiufengsun/TokenTracker/blob/0fbecdeb288064ad5828f90af75304821106f421/src/lib/antigravity-cli-limits.js)、[status line 归一化](https://github.com/xiufengsun/TokenTracker/blob/0fbecdeb288064ad5828f90af75304821106f421/src/lib/antigravity-statusline.js)

| bucket ID | 语义 | TokenTracker 字段 |
| --- | --- | --- |
| `gemini-5h` | Gemini 5 小时 | `quaternary_window` |
| `gemini-weekly` | Gemini 每周 | `tertiary_window` |
| `3p-5h` | Claude and GPT 5 小时 | `secondary_window` |
| `3p-weekly` | Claude and GPT 每周 | `primary_window` |

归一化只接受 0–1 范围的有限 `remaining_fraction`，转换为已用百分比，保留有效绝对重置时间，丢弃 `disabled` 桶、已重置窗口及未知 ID。不会从逐模型剩余比例或重置时间远近猜测 5 小时／每周。Google 的 `/usage` 文档也明确这两组各自共享周窗口和五小时窗口。[官方模型额度说明](https://antigravity.google/docs/cli/commands/usage#interactive-panel-features)、[归一化实现](https://github.com/xiufengsun/TokenTracker/blob/0fbecdeb288064ad5828f90af75304821106f421/src/lib/antigravity-statusline.js)

快照超过 2 分钟标为陈旧，超过 30 分钟不再提供；窗口重置也会提前终止有效期。采集器只保存额度字段，不保存邮箱或会话信息。因此若另做 Android 多账户快照同步，需要另外设计可信的账号绑定，不能单靠四个数字认定对应当前 OAuth 账号。[缓存策略和隐私筛选](https://github.com/xiufengsun/TokenTracker/blob/0fbecdeb288064ad5828f90af75304821106f421/src/lib/antigravity-statusline.js)、[隐私和缓存回归测试](https://github.com/xiufengsun/TokenTracker/blob/0fbecdeb288064ad5828f90af75304821106f421/test/antigravity-statusline.test.js)

## 成功证据与验证边界

- **HTTP 的真实对照验证声明**：QuotaBar 的 DECISIONS 与 PITFALLS 描述同一 Windows 账号：未版本化身份只收到 `3p`，版本化 CLI 身份收到四个已知桶，旧 `1.0.0` 可复现 Gemini 消失。atic 的源码注释记载专用 summary UA 在 2026-11-30 返回两个家族。这些是各自作者的实测记录；本次未用本仓库真实账号重复该探测。[QuotaBar DECISIONS](https://github.com/tverma101/QuotaBar/blob/c54b4d8d59cf3d126913af97d955a56338051394/windows/docs/DECISIONS.md)、[QuotaBar PITFALLS](https://github.com/tverma101/QuotaBar/blob/c54b4d8d59cf3d126913af97d955a56338051394/windows/docs/PITFALLS.md)、[atic 源码](https://github.com/chrx3/atic/blob/28cfd65b768da0ecc2de8f37efee63eaf97991f3/apps/atic/src/quota/antigravity_usage.rs#L37-L53)
- **真实账号验证声明**：TokenTracker 维护者在 #1210 中明确说已用发布的 macOS 包读取 Gemini 和 Claude/GPT 的全部四个窗口；这是项目维护者声明，不是本次调研者的独立实测。[v1.5.38 说明](https://github.com/xiufengsun/TokenTracker/issues/1210#issuecomment-7351467758)、[v1.5.40 说明](https://github.com/xiufengsun/TokenTracker/issues/1210#issuecomment-7367795802)
- **模拟测试**：`antigravity-statusline.test.js` 使用假的命令执行器和人工 JSON，检查 CLI 调用、支持性判断、字段映射、过期规则、空快照与隐私过滤；测试明确不应由 TokenTracker 的 fetch 发起额度请求。这些测试证明接线和解析，不等于真实 Google 接口验证。本次未运行上游测试。[测试源码](https://github.com/xiufengsun/TokenTracker/blob/0fbecdeb288064ad5828f90af75304821106f421/test/antigravity-statusline.test.js)
- **其他项目的真实样例**：ShareCodex 的今日提交改读 `agy -p /usage --output-format json`，其测试注释明确样例来自真实命令返回，含非满额 Gemini weekly 和 5h，以及耗尽 Claude weekly 后被禁用的 5h 桶。代码可作为独立来源佐证；本次未确认其复制许可。[提交和真实样例](https://github.com/KoukeNeko/ShareCodex/commit/d0310ab771ee1a1779d33d9fcf38b24e135f7f25)
- **magpie 路线**：其读取器使用官方 CLI，新版选择 `agy usage --output-format json`，旧版选择只读 `/usage`；配额来自明确的组／桶而非模型列表。最新 agy-tui 提交说明测试使用假 `agy` 和录制报告，并明确未做真实账号验证，不能把这条测试声明提升为真实接口成功。[读取器](https://github.com/magpie-community/plugins/blob/62795ac5c4d417d7b918100fb0419535863566ba/packages/agy-cli/usage.mjs)、[测试声明](https://github.com/magpie-community/plugins/commit/62795ac5c4d417d7b918100fb0419535863566ba)

## Android 接入判断

| 路线 | 可以直接复用的部分 | 仍需解决的部分 |
| --- | --- | --- |
| 移植 TokenTracker 的归一化 | 四个明确 ID、比例校验、disabled／过期判断、重置时间；MIT 下保留许可与署名 | 仅移植解析器不会产生数据源 |
| Android 内直接运行 `agy` | 理论上可尝试官方 Linux ARM64／musl 包 | 官方 1.5.22／1.5.23 发行物只有 macOS、Linux、Windows，没有 Android 发行物；本次没有验证 musl 二进制在 Android 沙箱中运行、登录、存储及后台进程是否可用，既不能宣称已支持，也不能仅凭名称断言绝对不可运行 |
| 电脑／自托管桥接官方 CLI 结果 | 能提供有明确 5h／weekly 标识的四窗口 JSON | 新增外部宿主、认证和账号绑定、传输与陈旧数据处理；不能悄悄作为手机独立查询的等价替换 |
| 直接 HTTP 查询共享窗口 | QuotaBar 的版本化 summary 请求和已知窗口解析可以移植到 Kotlin，保留当前手机 OAuth 和后台刷新流程，不需要 CLI | 以已验证的客户端版本和 daily 来源接入；要做请求身份、完整四窗口、部分响应、错误和缓存回归；不要复制专有代码或接受无前缀主机的满额占位值 |

官方发行物包含 `agy_cli_linux_arm64_musl.tar.gz`，所以 Android 兼容性应作为尚未验证的问题，而非已被证明不可能。[官方 1.5.22 发行物](https://github.com/google-antigravity/antigravity-cli/releases/tag/1.5.22)、[官方 1.5.23 发行物](https://github.com/google-antigravity/antigravity-cli/releases/tag/1.5.23)

## 本仓库拟采用的移植范围

以 QuotaBar 的 MIT 实现作为版本化汇总请求／四个明确 bucket 的解析参考，采用当前已有实测声明的 `antigravity/cli/1.5.22` 兼容身份。继续使用 `daily-cloudcode-pa.googleapis.com`，不照搬上游可能访问无前缀主机的 fallback；移除上轮用逐模型 Gemini 数据补齐共享窗口的路径。[QuotaBar 请求入口](https://github.com/tverma101/QuotaBar/blob/c54b4d8d59cf3d126913af97d955a56338051394/windows/plugins/antigravity-cli/plugin.js#L490-L509)、[当前版本实测线索](https://github.com/AIExpedite/aiexpedite-local-terminal/commit/5180b7dd9ef98ee16179d99e53e9b6943ac07939)

直接移植 MIT 代码或其实现时应随应用保留原许可及版权署名；AIExpedite 只用作已公开协议事实的交叉核对，不复制专有代码。TokenTracker 的 CLI 读取与归一化可作为明确四窗口契约和回归样例的对照来源，不能替代手机所需的数据传输层。

**验证边界**：这份研究报告核对了上游源码、测试和真实账号验证声明，未提前认定本仓库修复已通过。后续本仓库 MockWebServer 测试只能证明请求与解析兼容；真实 Google 订阅账号刷新仍应单独记录结果，不能用模拟四窗口响应替代实账号验证。
