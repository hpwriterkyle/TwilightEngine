# KrSkill：Paper 技能输入与限流

双端均使用 TwilightEngine 0.5.0 和配套 KrSkill 扩展，重新连接后执行 `/twui on`。

## 根因

旧版本按键会发送 `/krskill press R`。Paper/Spigot 的聊天命令 spam 统计在命令进入插件之前就可能执行，因此即使插件本身有技能冷却，快速按键仍会出现 `Kicked for spamming`。

## 引擎分支的处理

- 技能按键现在调用 `krskill` 模块的 `press` 动作，服务端直接调用技能，不再发送 `/krskill press ...`，也不会在控制台产生每次按键的 `issued server command` 日志。
- 客户端保留同技能 150ms 去重、全局 80ms 间隔和 1 秒 10 次上限；超出的输入丢弃，不排队补发。
- 服务端业务入口再次执行 80ms 间隔和 1 秒 10 次上限，防止伪造客户端或异常客户端刷消息。
- 断线会清空客户端限制；SHIFT+F 菜单请求仍独立限制 250ms。
- `/krskill press R` 仍保留给管理员/旧客户端手动兼容使用，但旧客户端继续走聊天命令时仍可能受 Paper spam 规则影响。推荐更新两端。

不需要添加命令白名单，也不需要关闭 Paper 限流。
