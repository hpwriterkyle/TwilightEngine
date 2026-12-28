# 第三方组件

本项目迁移了用户提供的 KrStrengthen / ChaReforge 源码与规则。现存作者信息与历史代码保留在源码和 reference 中。

libs/nbt-runtime.jar 来自用户本地 ChaReforge 1.2.62 JAR 中已重定位的 Item-NBT-API 2.15.2，仅包含 com.github.ginirohikocha.nbtapi 命名空间；其 Maven 元数据随该依赖文件保存。SX-Item 4.5.10、Paper API、Fabric API、Fabric Loader 不打入对应发布插件，仍需按各组件约定安装。
