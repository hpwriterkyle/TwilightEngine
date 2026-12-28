# 1.1.9 AP 精力修复

1. 停止服务器，用 KrSkill-1.1.9.jar 替换 1.1.8；客户端继续使用 krskillkeybind-1.1.0.jar。
2. 在现有 AP 永夜资源核心脚本中，把 jlnow 的注册行改为：

```js
Utils.registerOtherAttribute("精力当前", 0.0, "jlnow")
```

同目录 yn_resource_core.js 是根据用户提供内容生成的完整版本，仅修正 jlnow 注册名称，保留其余魔力/精魂逻辑。
应替换原来的脚本，不要把两个同 placeholder 的资源核心脚本同时放入 AP。

3. AP 的 attribute.yml 会保存并优先使用以前注册过的名称，因此只改 JS 可能不够。检查并修改以下**已有节点**，保留文件其他内容：

    attribute.key.other.jlnow: 精力当前
    attribute.key.other.jlmax: 精力上限
    attribute.key.other.jlregen: 精力恢复

上面是点分路径，实际 YAML 应编辑对应层级：

    attribute:
      key:
        other:
          jlnow: '精力当前'
          jlmax: '精力上限'
          jlregen: '精力恢复'

4. 重启服务器，确保 AP 先加载资源脚本；检查 %ap_jlnow:max%、%ap_jlmax:max%、%ap_jlregen:max%。
5. 默认进入游戏精力 100，上限基础 100 + AP 额外属性，每秒恢复基础 10 + AP 额外「精力恢复」；停止消耗后至少等待 2 秒。

registerOtherAttribute 的第二个参数是战斗力系数，不是属性初始值。因此脚本中的 3.0 / 8.0 不代表精力上限为 3 或每秒恢复 8。
可通过 KrSkill config.yml 的 stamina.base-max 和 stamina.regen-per-second 调整基础数值；若基础数值完全由其他 AP 源提供，可将对应配置设为 0。

KrSkill 1.1.9 不再注册属性，直接使用 AP 的 placeholderKey 将 jlnow / jlmax / jlregen 映射到实际属性名；缺失或重名时停止使用精力并限频记录明确原因，不向 AP 传入空属性名。
精力当前与原魔力脚本一样使用普通 AP 属性源 永夜-精力当前，恢复由 KrSkill 的每秒任务处理。它不会改动魔力脚本恢复频率，也不会额外在 AP RUNTIME 中执行精力恢复。
此版本精力不跨服务器重启持久保存；玩家 AP 数据源保留时不会因为 /krskill reload 自动补满。AP 已清除玩家数据时会重新初始化满精力。

尚未在真实服务端完成联机验证；已补充属性映射、重名/缺失处理、AP 额外属性、精力消耗、恢复延迟和重载的回归测试。
