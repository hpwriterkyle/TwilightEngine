# KrSkill 1.9.5：恢复背包窗口外左键丢弃

本次只更新服务端插件，客户端 Mod 不需要更新。替换 `server/KrSkill-1.9.5.jar` 后重启服务器或执行 `/krskill reload`。

Q 键丢弃仍然被拦截并用于 Q 技能槽；玩家在背包中把光标上的物品拖到背包窗口外，用左键点击丢弃时会恢复原版丢弃行为。服务端通过 `InventoryClickEvent` 的窗口外槽位 `-999`、`WINDOW_BORDER_LEFT` 和非空光标物品识别该操作，并只放行紧随其后的一个 `PlayerDropItemEvent`。窗口外右键、空光标、普通 Q 丢弃不会被放行。

客户端 Mod 不变，Q 键仍不能直接丢弃。235 项服务端测试通过，尚未在真实客户端联机测试。
