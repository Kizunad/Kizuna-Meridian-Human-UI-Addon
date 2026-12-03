# Kizuna's Meridian Human UI Addon

独立的人体客户端表现附属，同时依赖 Human Addon 与 Meridian UI Addon。

- [职责与当前能力](docs/wiki/Home.md)
- [构建、安装与验证](docs/wiki/Integration.md)
- [中焦周天光迹与扩展](docs/wiki/Routes.md)

Java 25 / Minecraft 26.2 / Fabric。采用 [PolyForm Noncommercial 1.0.0](LICENSE)。

## 构建与测试

不需要维护者用的 kz 脚本。装好 JDK 25，把 [Kizuna-Meridian-Mod-Framework](https://github.com/Kizunad/Kizuna-Meridian-Mod-Framework) 和本仓克隆到同一个目录，在本仓目录运行：

```sh
python3 ../Kizuna-Meridian-Mod-Framework/scripts/siblings.py
./gradlew test
```

`siblings.py` 克隆缺的兄弟仓，并编好编译时要读的别的仓 JAR。GameTest、客户端验收和提 PR 的约定见[参与开发](https://github.com/Kizunad/Kizuna-Meridian-Mod-Framework/blob/main/CONTRIBUTING.md)。
