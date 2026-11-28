# docs 索引

> 只保留「当前有效」的文档在根目录；已被取代的一律进 `archive/`，不再维护。
> 最后整理：2026-11-27

## 当前有效（3 篇）

| 文档 | 用途 | 更新时机 |
|---|---|---|
| [`handover-2026-11-27.md`](./handover-2026-11-27.md) | **主文档 / 唯一入口**：速览、47 项功能明细、基础设施、设置界面、未完成项、技术障碍、风险、代码索引 | 每次功能变更 |
| [`gap-audit-1.23-vs-1.28.md`](./gap-audit-1.23-vs-1.28.md) | **缺口总账**：键层面 0 缺口；1.23.3 的 47 项运行时补丁逐项裁定（24 已实现 / 11 有键无实现 / 11 无键纯行为 / 1 不可行）；1.28.6 独有能力缺口 | 每补完一项 |
| [`key-diff-1.23-vs-1.28.md`](./key-diff-1.23-vs-1.28.md) | 键层面差集：222 vs 249，14 项仅 1.23 有、41 项仅 1.28 有、208 共有 | 上游发版时 |

## 数据（`data/`，供上表复现与定位）

| 文件 | 说明 |
|---|---|
| `keys_1233.txt` / `keys_1286.txt` | 两版设置键清单（一行一键） |
| `patch-status-1.23.3.tsv` | 1.23.3 的 89 个补丁按「已转发 / 已有替代 / 待移植 / 构建期」分类，`gap-audit` 的口径来源 |
| `patches-1.23.3.tsv` | 1.23.3 补丁全表（含 fingerprint 列） |
| `feature-map-1.28.6.tsv` | 1.28.6 的 249 键 → 混淆字段 → 反编译类文件映射，用于定位参考实现 |
| `hook-points-verified-9.20.0.md` | 已在 9.20.0 上核对过的宿主钩子点 |

## 归档（`archive/`，只读，勿再引用）

| 文件 | 为什么归档 |
|---|---|
| `roadmap.md` | 早期「唯一入口」路线图，职责已被 `handover` 接管 |
| `roadmap-il-base.md` | IL（Innocent Lab）底座方案，已决定**不采用**，1.23.3 继续作底座 |
| `hook-points.md` | 1.23.3 源码侧的钩子点清单，实际实现后被 `data/hook-points-verified-9.20.0.md` 取代 |
| `fingerprint-verify.md` | 1.23.5 的 103 个 Fingerprint 验证待办表，本项目改为自研 hook 后不再适用 |
| `feature-status.md` | 38 键实现状态旧快照（现为 47 项功能，见 `handover` §2） |
| `patch_list.tsv` | 被 `patches-1.23.3.tsv` 完全覆盖（后者多 fingerprint 列） |
| `injected-refs.txt` / `new_classes.txt` | 反编译分析中间产物，结论已写入 `gap-audit` 与 `handover` |
