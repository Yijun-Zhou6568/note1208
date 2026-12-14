# B 原始用例图框架（原版软件，不含本次新增功能）

> 用途：画原始软件用例图前的文字底稿。只描述原版已有功能，标签、富文本、搜索增强、快捷手势等本次新增内容不画进原图。
> 分支：member-b-richtext　状态：本地草稿，未提交、未推送。

## 1. 参与者（Actor）

| 参与者 | 类型 | 说明 |
|---|---|---|
| 用户 | 主要参与者 | 便签的创建、编辑、管理和查看者 |
| 闹钟系统（AlarmManager） | 外部系统 | 到点触发提醒弹窗，由系统回调 |
| 桌面启动器 | 外部系统 | 接收便签快捷方式和桌面组件（widget） |
| GTask 同步服务 | 外部系统（可选） | 绑定账号后做云端同步；未绑定则不出现 |

> 画图建议：主用例图只画“用户”；闹钟、桌面启动器、同步服务按需要作为右侧次级参与者，不必都塞进第一张图。

## 2. 用例清单（按功能分组，附入口与代码位置）

### 2.1 便签管理
| 用例 | 入口 / 触发 | 代码位置 |
|---|---|---|
| 新建便签 | 列表页新建按钮、编辑页菜单“新建便签” | `NotesListActivity` 新建；`NoteEditActivity.createNewNote()` |
| 查看 / 编辑便签 | 列表点击条目 | `NotesListActivity.onItemClick()` → `NoteEditActivity`（ACTION_VIEW） |
| 删除便签 | 编辑页菜单删除；列表多选后批量删除 | `NoteEditActivity.deleteCurrentNote()`；`NotesListActivity` 多选 `R.id.delete` |
| 移动便签到文件夹 | 列表多选后“移动” | `NotesListActivity` 多选 `R.id.move` |
| 多选 / 全选 / 取消全选 | 列表长按进入多选模式 | `NotesListActivity` ActionMode（全选、取消全选） |
| 分享便签 | 编辑页菜单“分享” | `NoteEditActivity.sendTo()` |
| 发送快捷方式到桌面 | 编辑页菜单“发送到桌面” | `NoteEditActivity.sendToDesktop()` |

### 2.2 便签内容编辑
| 用例 | 入口 / 触发 | 代码位置 |
|---|---|---|
| 编辑正文 | 编辑页输入框 | `NoteEditText`；普通模式 `mNoteEditor` |
| 切换普通 / 清单模式 | 编辑页菜单“清单模式” | `NoteEditActivity.onCheckListModeChanged()`、`switchToListMode()` |
| 勾选 / 取消勾选清单条目 | 清单行复选框 | `NoteEditActivity.getListItem()` 复选框监听 |
| 设置字号 | 编辑页菜单“字号” | `NoteEditActivity` 字号选择面板，存 SharedPreferences |
| 设置背景色 | 编辑页背景色按钮 | `NoteEditActivity` 背景色选择面板 |

### 2.3 提醒
| 用例 | 入口 / 触发 | 代码位置 |
|---|---|---|
| 设置提醒时间 | 编辑页菜单“提醒” | `NoteEditActivity.setReminder()` → `DateTimePickerDialog` |
| 取消提醒 | 编辑页菜单“删除提醒” | `WorkingNote.setAlertDate(0, false)` |
| 到点提醒查看 | 闹钟到点弹窗 | `AlarmReceiver` → `AlarmAlertActivity`，可跳回编辑页 |

### 2.4 文件夹管理
| 用例 | 入口 / 触发 | 代码位置 |
|---|---|---|
| 新建文件夹 | 列表页菜单“新建文件夹” | `NotesListActivity` `menu_new_folder` |
| 查看文件夹 | 文件夹上下文菜单 | `NotesListActivity` `MENU_FOLDER_VIEW` |
| 重命名文件夹 | 文件夹上下文菜单 | `NotesListActivity` `MENU_FOLDER_CHANGE_NAME` |
| 删除文件夹 | 文件夹上下文菜单 | `NotesListActivity` `MENU_FOLDER_DELETE` |

### 2.5 检索与其他
| 用例 | 入口 / 触发 | 代码位置 |
|---|---|---|
| 搜索便签 | 列表页菜单“搜索” | `NotesListActivity` `menu_search`（原版为系统搜索入口） |
| 导出文本 | 列表页菜单“导出文本” | `NotesListActivity` `menu_export_text` |
| 账号同步 / 取消同步 | 列表页菜单“同步” | `NotesListActivity` `menu_sync` → `GTaskSyncService` |
| 设置 | 列表页菜单“设置” | `NotesPreferenceActivity` |

### 2.6 桌面组件（Widget）
| 用例 | 入口 / 触发 | 代码位置 |
|---|---|---|
| 添加 / 更新桌面便签组件 | 编辑保存后按组件类型刷新 | `NoteWidgetProvider_2x / 4x`；`NoteEditActivity.updateWidget()` |

## 3. 用例关系建议

- **包含（include）**
  - 字号、背景色为可选扩展，不是编辑必经的 include。
  - “设置提醒时间” include “选择日期时间”。
  - “清单模式编辑” include “勾选清单条目”。
- **扩展（extend）**
  - 批量删除用独立用户关联，不强行使用 extend。
  - 批量移动用独立关联。图源码见 B-用例图.puml。
- **参与者关联**
  - 用户：关联 2.1～2.5 全部用例。
  - 闹钟系统：被“到点提醒查看”关联。
  - 桌面启动器：被“发送快捷方式到桌面”“桌面组件”关联。
  - GTask 同步服务：被“账号同步”关联（未绑定账号时可省略）。

## 4. 画图布局建议

1. 左侧画参与者“用户”，右侧按 2.1～2.6 分组画用例椭圆，分组用 UML 系统边界框圈起来。
2. 主图先画高频核心用例：新建、编辑、删除、搜索、文件夹管理、设置提醒；分享、桌面组件、同步、导出文本可放次级位置或另画一张扩展图。
3. 原图只反映原版；本次新增的标签筛选、四种文字格式、实时搜索增强、左右滑动手势，统一留到“维护后用例图”再画。

## 5. 待补

- [x] 已渲染成图（2026-12-10）：`B-用例图-原始.png`、`B-用例图-维护后目标.png`，源码 `B-用例图.puml`。PlantUML 1.2024.7 + smetana 布局 + Microsoft YaHei，150dpi，中文显示正常，可直接插入 Word/PPT。注意：原始图的“新建与编辑便签”因 extend 关系被自动排到右侧，属布局结果，不是画错。
- [ ] 真机跑通后，核对每个用例的实际入口和文案，补真实截图作为用例图佐证。
- [ ] 与 A 对齐：用例图与架构图、类图的命名保持一致。
