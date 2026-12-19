# 构建、安装与验证

新版界面里，体表、肌肉和器官窗口按身体构型列出部位状态。体表窗口的正文由 `HumanSurfaceReadout` 给：左边是按伤势上色的平面人形，右边受伤部位从重到轻一处一行（躯干用单字叫法，读数写「当前/上限」的整数、受伤的往下取整，下面一条 HP 条），受伤几处就列几行；后面写「其余几处无伤」（没有伤写「全身无伤」）和「境界 · 年龄/剩余寿元 年」。身上带着治疗附属的伤势效果时，人形下方多一行「伤势：…」，和立体模型那一面摘要里的是同一行。人形的格子从大到小画、每格带一圈深色描边，相邻部位之间有分隔线，脖子和手这样的小格颜色完整；体表小窗里的人形是同一套画法。在体表窗口按右键可以逐层显示骨架与内部结构，这时正文换成立体模型。锁住体表时默认画人形：伤处按还剩的 HP 分三档上色（三分之二以上黄、三分之一以上橙、再少红），旁边从重到轻最多列五处，末行写其余几处无伤或另有几处有伤。右键小窗可切成全表，躯干五处三个一行，左右臂各按上臂、前臂、手排列，腿按大腿、小腿、足排列，只有受伤的数字换色；小窗里的 HP 只写整数，受伤的往下取整。肌肉小窗第一行是疲劳比例最高的一块肌肉和它的疲劳焦耳数，下面四肢各一行，条长是该肢各肌肉的疲劳总和占容量总和的比例。器官小窗默认只列正在加工或缓存里有真元的器官（正在加工的排前面，最多四行），标题行写其余几个空闲；右键可切成「全部」，按构型顺序三列列出每个器官的缓存。

新版界面里，在体表窗口的右键菜单里打开「概况小窗」后可以单独锁住境界、年龄、剩余寿元（整年）及有效负重（整千克）。中焦小窗第一行是在途批次的元数，下面的条是这一批在周天里走了多少，末行是圈数和脑耐力。各页共用本连接的身体观察，重进时由框架按锁定状态恢复。

中焦以完整人体画布展示周天，参考吐纳把资源图与独立操作组件放在场景边缘。
贴图采用透明像素图；文字、按钮与资源条通过 UI Addon 的 `MeridianTheme` 跟随工作区主题。
气团沿真实闭环路线移动，关口红绿收缩圈与简短提示共同表达冲关时机；开始与自动位于底部中央。
`CultivationLayoutCheck` 在同一真实会话中验证深浅主题、紧凑尺寸、控件不重叠与人体拖动，
`ResponsiveJourney` 继续验证检视与吐纳的五组尺寸。

外壁储备使用独立窗口，从「修炼 → 外壁储备」进入，权限沿用中焦残卷。新版界面里它也在 E 背包左边的入口列上（排在功法之后、设置之前），图标是 `assets/meridian_human_ui/textures/gui/icons/<风格>/reserve.png`，三种图标风格各一张；没读中焦残卷时图标变暗、点了不开。
中焦不再显示原外壁小图与动员开关。新窗口以经脉横截面作为背景，金色脂肪层表示全身外壁真元，
内腔始终保持中空。百分比先按每份真元的量与密度换算体积，再除以总外壁容量；图片按圆环面积裁切，
并非直接把百分比当作图像高度。中央显示内腔真元量，下方保留外壁储量与「使用／停止使用」按钮。
将鼠标移到顶部百分比可查看精确体积，停在剖面中央不会弹出遮挡图像的账本提示。

背景与脂肪层来自 Sunburst 剖面图，正式资源在 `textures/gui/reserves/section.png` 与 `fat.png`。
动员提取被权威快照确认后，短亮点由外壁向内腔移动；突破燃料不会显示为普通提取。
储量在已确认快照间平滑过渡，重复比例不重启动画，静态模式直接显示最新填充并关闭亮点。
关闭外壁窗口停止普通动员，不停止周天；正在突破时仍由中焦管理燃料。
停止周天仍沿用服务端规则，同时停止动员。关闭未运行的中焦窗口不影响独立动员。

`WallReserveModule` 直接读取通用 UI 已验证的身体快照，`CultivationActions` 为两个窗口统一输入序号。
客户端不引入第二条身体同步通道或外壁余额。`WallReserveViewTest` 验证混合密度、空容量及可见圆环面积；
`WallReserveJourney` 通过正式命令准备资源和真实点击验证四档填充、紧凑浅色布局、真实动员、跨窗输入与关闭行为。

检视窗口的信息区首行显示「年龄 / 寿元：18.0 年 / 62.0 年」等只读数据，未选中或已选中对象时都保留。年龄来自权威 `vitality.age_seconds`，剩余寿元为上限减年龄和额外支出，最低为零；按一年 365.25 天换算并保留一位小数，不在客户端累计时间。玩家死亡重生后收到同一身体的新版本，初值一年费用会使 62.0 年变为 61.0 年。

`env -u DISPLAY -u WAYLAND_DISPLAY LIBGL_ALWAYS_SOFTWARE=1 xvfb-run -a -s "-screen 0 1920x1100x24" ./gradlew :client:runSmoke -PrevivalSmoke=true` 在真实整合服执行死亡、客户端重生与检视刷新，检查实际组件文字和 GUI 缩放 2、3，并输出 `REVIVAL_UI_OK` 与 `revival-*.png`。验收代码只在 smoke 源集中运行。

摘要的第三行是负重读数，例如「负重：18.0 / 224 kg · 轻（实重 9.0 kg）」：有效负重、负重上限、轻重档位和随身实重，悬浮说明写走、跑时腿多累几成和四档各从多少千克算起。数和文字都来自必装的负重附属（`meridian_burden`，硬依赖）：服务端算好读数发给玩家自己的客户端，本包经 `BurdenClient.reading()` 取最新一份、用 `BurdenReadout` 写成字，不重算。读数还没到时显示「负重：等待同步」，Weights 算不出时显示「负重：算不出 · 按超载计」。检视窗口开着时 UI 每个客户端 tick 核对摘要行，读数变了就换字。分档规则见负重附属 Wiki 的「检视里的负重读数」。

身上挂着伤势状态效果（治疗附属挂的腿伤、臂伤、手废、头晕等）时，摘要再多一行，例如「伤势：手废、腿伤 Ⅱ」，悬浮说明里每样一行，讲它碍着什么。没有伤势时没有这一行。名字和说明用治疗附属的语言键（`effect.meridian_vanilla_healing.<名>` 和它的 `.note`），本附属只读玩家身上的效果表，不重算伤势；`HumanInjuryLineTest` 盯拼法和先后。治疗附属是必装依赖。

出身给了四肢耐力（Human 身体进度 `meridian_human:origin_physique` 的 `enduring_limbs`，目前是天煞孤星）时，摘要最后再多一行 `meridian_human_ui.physique.enduring`（「天煞孤星出身，四肢耐力为常人 ×1.2。」），倍率和 Human 的 `HumanPhysique` 一致，`HumanPhysiqueLineTest` 核对。

中焦入口锁着时，新版入口列灰图标悬停说缺哪一卷：没读札记说《炁脉札记》，读过札记说《中焦残卷》（措辞用 UI 附属的 `meridian_ui.locked.reason`）。

同样的无头命令加 `-PburdenSmoke=true` 在真实整合服验收这一行：清空随身物品后显示 0 kg「轻」；检视窗口不关，服务端往主库存放 35 块石头后变成「70.0 / 224 kg · 重」，再放到 112 块变成「224.0 / 224 kg · 超载」；每次都要求读数到客户端后最迟两个客户端 tick 换好字，不等下一份身体快照；中间把鼠标停在这一行截一张悬浮说明。输出 `BURDEN_UI_OK` 与 `burden-*.png`。

Players-Animation 的必装 JAR 提供双体型骨架与打坐资源，验收装配不启用外置动画资源补丁。吐纳预览按当前玩家体型采样骨矩阵，本包开脉光迹继续通过同一挂点附着；外世界动画由 Human 的统一调度点选择。实际位移先正式结束权威吐纳，再切换走路或疾跑，客户端光迹不参与这一判定。

2026-10-21 在原仓完成 Java 17 构建、3 项整体回归及 smoke 源集编译，完整装配重建到 `D:/Minecraft/Meridian-Animation-Integrated-20261021`。Windows 单机通过真实走跑停止、正式吐纳、第三人称打坐、移动结束会话和开脉骨架附着；开脉整体回归通过真实 15 秒流程、三视图、预警、中断、正常完成、OP 反馈、减少动态及零粒子设置。两个真实客户端分别使用 default、slim，完成追踪、补发去重、卸载重入、换维度、实体替换重生、断线清理、重连无旧动作和新请求播放，最终标记 `NETWORK_ANIMATION_ALL_PASS` 与双方客户端通过文件齐全。日志、截图及装配哈希保存在该目录的 `evidence/20261021/`；临时动画诊断入口已在验收后归档清理。逐帧关节和持物挂点校准、第一人称及装备适配仍按动画仓库记录单独验收。

开脉表现新增必需 `meridian_ui_opening_effects` 接线。`HumanOpeningEffects` 从 Human 原经脉网格提取沿解剖方向的路线，为打坐附着提供骨架混合权重，读取 Human shared 中 `HumanOpeningConditions` 的全身／局部维持阈值。UI 的 `OpeningOverlay` 统一渲染进度分界、流光、预警、结果和声音，三个视图共用权威快照及持久显示设置。没有人体坐标进入 Framework，也不依赖 Human 服务端计算类。

开脉另有一段立体示范：经脉窗口右上角点「示范」，就在窗口自己那具身体上演一遍——先补到八成、凝聚真元、计时走到一半跌破六成归零、补回去走满开成，左下角三条横条（全身经脉、要开的这条、计时）带着起手线和维持线。通用的演法在 UI 仓（`MeridianSceneExtension.meridianDemo()`、`OpeningDemo`），本仓只出数据：`HumanCultivationPanel.meridianDemo()` 指向 `assets/meridian_human_ui/scene_demos/opening.json`，字在语言文件的 `demo.meridian_human_ui.opening.*`。`HumanOpeningDemoTest` 把示范里的刻度线和字里的数字对着 `HumanOpeningConditions` 核对，规则改了它先红，示范要跟着改。缺省冒烟（`:client:runSmoke`）最后把这段示范放一遍，逐帧留图 `screenshots/opening-demo-*.png`。示范排在缺省冒烟的最后，前面任何一步没过都走不到它；只验这一段用 `./gradlew :client:runSmoke -PopeningDemoSmoke=true`：切到中文、新开一个世界、OP 解锁、打开经脉窗口，把示范放一遍再收起，在新版界面里验，留图 `screenshots/opening-demo-modern-*.png`，结果标记 `OPENING_DEMO_JOURNEY_OK MODERN`；再加 `-PopeningDemoClassic=true` 换到旧版界面，留图 `opening-demo-classic-*.png`，标记 `OPENING_DEMO_JOURNEY_OK CLASSIC`。两趟要各留各的图时用 `-PsmokeRunDir=build/<目录>` 分开运行目录（缺省都是 `build/smoke`，后跑的会清掉先跑的）。

「开脉」灰着时写的差额由 `HumanOpeningNeeds` 算：门槛读规则里的 `HumanOpeningConditions`，占比和服务端裁定一样按体积算，`HumanOpeningNeedsTest` 对着服务端的卡片核对。真客户端验收用 `-PopeningEntrySmoke=true`（加 `-PopeningEntryClassic=true` 验旧版界面），截没读内观卷、真元不够、操作窗口、真元够了、已开始、被服务端拒绝六张；开始和暂停都只点一次，没成就判失败。

开脉单机回归使用 `./gradlew :client:runSmoke -PopeningEffectsSmoke=true`。这是测试入口选择，完整模组装配不变。它创建独立世界，只用 OP 解锁和补量，然后通过正式吐纳按钮及画布输入维持真实 15 秒开脉，检查三视图、自然完成、接近维持阈值、暂停回退、OP 完成及减少动态设置。结果标记 `OPENING_EFFECTS_JOURNEY_OK`，关键帧为 `screenshots/opening-*.png`；测试代码不进入生产 JAR。打坐验收要求动画模型及 `meditate` 资源齐全。

验收截图等待 UI 收到对应权威状态，不能以服务端命令返回代替客户端实际显示。暂停额外检测 3D 画布内的暗红像素；活动期间验证减少动态和零粒子上限，完成后恢复默认显示设置。WN 使用独立目录 `D:/Minecraft/Meridian-Opening-Effects-20261020`，自动验收与手动游玩分别使用 `smoke/`、`play/` 存档。运行依赖复制后校验 SHA-256，开发源集验收 JAR 不进入手动游玩装配。

必需接线 `meridian_ui_scene` 提供窗口标题、锁定提示、完整场景组件及经脉页附属操作。`HumanCultivationPanel` 通过修炼页独立“中焦”悬浮窗口展示周天，也可从经脉模型下方的“周天”图标打开；重复打开聚焦同一窗口。吐纳保留透视打坐模型，周天保留人体与周边图像控件，两者均不嵌在经脉窗口内容区内。未使用中焦卷时菜单和队列均隐藏对应入口；真实右键后立即解锁，无须看完，没有八次练习门槛。窗口工厂和服务端保留各自权限校验。

`MeridianSceneExtension.Session` 的 `keyPress`、`keyRelease`、`cancelInput` 由窗口输入生命周期调用。
G 推力和空格冲关只处理活动周天窗口的键盘事件，按钮消费的空格不再冲关；切窗、最小化或离开工作区释放手动输入。
自动周天继续由服务器驱动，关闭周天窗口明确停止。绘制过程不轮询全局键盘状态。

中焦不铺底部整块控制条。左上气团显示在途真元与圈数；外壁储备保留独立窗口与入口，展示经脉横截面、体积占用与“使用”按钮，中焦内不再放重复按钮。
详细密度和成本放在对应图像的悬浮说明。顶部推力条保留安全刻线，底部中央复用吐纳的开始按钮和自动勾选行，
「突破真炁」移到经脉模型下方的操作队列，只读取当前权威快照中的 `breakthrough_available` 控制显隐；正在突破时保留状态入口。窄窗口缩小资源图，所有操作都有独立组件身份与命中范围。

手动时，右侧指示圈只在呼气且服务端已武装关口时收缩，到目标时刻与固定圈重合并变绿；
提示明确写出「空格 冲关」，成功后圈宽变化并显示「已通过」。下方四点记录本圈通过的关口。
人体上的关口标记沿真实连接定位，随相机旋转；气团位置只在相邻已确认进度之间插值，断流后停在最后确认位置，
不能用动画提前通过关口。减少动态时关闭移动气团和装饰绕行，并固定指示圈半径，按键时机仍以文字和颜色提示。
动态按钮左键切换静态模式，右键循环调整光点上限；该偏好由 UI Addon 统一保存。

自动时，关口控件切换为脑部图像、实时脑耐力、暂停线与恢复线，常显低于80%暂停、恢复至至少90%继续、效率与「不耗精力」。休息阶段继续显示恢复中的耐力比例。
尚未收到服务端参数时只说明规则；运行前不显示已经过时的存档耐力比例。
状态来自身体快照中的 `human:cultivation`，暂停线、恢复线、效率、呼吸周期和命中窗口均来自 `CultivationState`。
`CultivationView` 汇总快照与关口提示，`CultivationControls` 负责生命周期和输入，`CultivationGauges` 绘制图像；
客户端不引用服务端计算或保存资源账本。

`CultivationJourney` 按组件 ID 点击开始与自动，不依赖五等分坐标；关口颜色检查只读取实际关口组件区域。
深浅主题及紧凑布局截图为 `middle-jiao-layout-*.png`，连续动画帧为 `middle-jiao-motion-*.png`。
`CultivationLayoutCheck` 还验证动态按钮左右键、档位循环及恢复动态，标记为 `CULTIVATION_MOTION_CONTROLS_OK`，
静态截图为 `middle-jiao-static.png`。

`MeridianSceneJourney` 经真实操作队列验证三个独立窗口、重复打开不重建场景、切窗释放吸气以及分别关闭的生命周期。
截图为 `meridian-restored-breathing.png` 与 `meridian-restored-practice.png`；关掉经脉导航不影响两个独立练习。

完整 smoke 增加聚气和中焦两卷真实右键阅读及独立解锁、自动吐纳复选框真实点击和80%停止。仅使用札记时菜单只有经脉；右键聚气卷后新增吐纳，右键中焦卷后新增中焦，无须完成播放。逐阶段检查实际菜单按钮与权限目录一致、没有“固定／取消固定”按钮，未解锁及重置后直接打开均被拒绝，截图为 `cultivation-menu-notes.png`、`cultivation-menu-gathering.png`、`cultivation-menu-all.png`。两卷阅读各截 `gathering-reading.png`、`middle-jiao-reading.png`。中焦阶段截 `middle-jiao-unlocked.png`、`middle-jiao-automatic.png`，红/绿关口截图前统计控件区域的纯红、纯绿像素，红态必须只有红圈、绿态必须出现绿圈，否则继续等下一关（最多五圈）。突破前先停周天，等脑耐力自然恢复到 97%，再用沉淀阶段同一条 OP 命令补回候选内腔后自动启动，避免自动周天按 80% 规则中途停机；突破提前停止时失败信息附带候选、外壁、运转与脑耐力，便于区分原因。自动周天只耗脑耐力；主动动员仍另耗脾耐力与精力。自动效果与突破状态以服务端身体为准。

UI 仓的标题画面 demo 已于 2026-10-22 退役，其检查点改在本 smoke 的真实玩家身体上执行，保存重启后依次运行：
- `BodyViewerJourney`（原 `uiSmoke`）：五层显示与 GPU 实际出图，骨架/肌肉点击，背侧肌肉聚焦转向，全部可见器官与当前境界可见经脉的聚焦、真实点击及信息，服务端推送刷新保留视角与选择，中键回到全身，多层勾选、隐藏清除选择、全层关闭不可选，眼球叠加点击，关窗清理。截图 `body-*.png`，标记 `BODY_VIEWER_JOURNEY_OK`。
- `ResponsiveJourney`（原 `responsiveSmoke`）：1440×1000（GUI 2/4）、960×720（GUI 3）、1920×1080（自动/GUI 2）下，身体与吐纳窗口的边界、互不覆盖、组件与选择保留、详情滚轮、心脏点击、吐纳控件命中、权威会话保持；首次开始必须先显示指引。截图 `responsive-*.png`，标记 `RESPONSIVE_JOURNEY_OK`。
- `ManualBreathingJourney`（原 `gatheringSmoke`）：检视窗口不含修炼操作、吐纳控件布局与悬浮明细、中键旋转、真实鼠标对准服务端粒子吸呼、吸满截断与呼空停止、吸呼音效播放与停止、精力消耗与真实摄入、关窗结束会话、独立重开与再次开始。截图 `breathing-*.png`，标记 `MANUAL_BREATHING_JOURNEY_OK`。

手动吐纳、独立场景（`MeridianSceneJourney`）和自动吐纳三段按整合服刻数推进（`ServerPace`）：服务端没走完一刻，这一段就不排下一步。机器负载高时整合服会整段卡住（日志里「Can't keep up」，2026-12-14 晚四次冒烟红都落后 100～400 刻），原先按客户端刻数排的点击和断言会抢在服务端处理前一步之前，每次红在不同断言上。

ServerPace 只保证服务端至少走一刻，不限制它跑在客户端前面；客户端帧率低时同样的步数里服务端走得更多，肺会提前吸满、吸气声按设计停掉。所以手动吐纳的吸气声不再按固定第 85 步检查，而是在吸气段内等到服务端视图处在「正在吸（action=INHALE）且肺未满也未空」时要求吸气声在播，整段等不到这个状态也算失败；肺满截断（第 140 步）、排空后松键停声（第 256 步）和关窗停声照旧检查。

smoke 启动时删除运行目录中的吐纳指引已读偏好，按新玩家配置验收。手动吐纳失焦即停止，Windows 运行时需让游戏窗口保持前台。体表剪影与原版玩家模型尺寸比对没有移植：该比对在退役前已失败，作为未完成项单独跟踪。环境守恒与续窗由 Human、Framework 逻辑回归覆盖。总时限放宽到 40 分钟（48 000 tick）。

完整单机 smoke 在上述三段与自动吐纳之后、死亡重生前运行 `CultivationJourney`，通过正式 OP 命令跳过八脉等待和攒量，真实网络手动两圈八次冲关、验证提纯、脾沉淀和动员、先测一次中断不退燃料，再保持真实60秒突破成功。标记为 `CULTIVATION_JOURNEY_OK` / `cultivation-journey-ok.txt`，截图 `cultivation-manual.png` 和 `cultivation-success.png`。随后继续残卷重生回归和原 GPU 内观 smoke。测试源集不进入正式JAR。

2026-10-20 已在完整装配的真实单机整合服通过，三个标记 `CULTIVATION_JOURNEY_OK`、`PROGRESSION_JOURNEY_OK`、`HUMAN_UI_SMOKE_OK` 均出现。成功相变实际连续运行60模拟秒，没有用调试指令设置境界或成功进度；另测中断清零、不退已耗燃料。验收还定位并修复了活动同tick重复提交造成伤害版本冲突的问题。

默认工作区中，本仓与 Human、UI、Progression、Framework、Inventory UI 等独立仓库同级，位置由 Framework 的 `scripts/workspace.gradle` 按装配清单提供，单个仓库可用 `-Pkizuna.dir.<清单 id>=<目录>` 改指。产物面向 Java 25；Gradle 守护进程按 `gradle/gradle-daemon-jvm.properties` 使用 JDK 25（Gradle 9.8.0、Loom 1.19.3）。这些仓库都通过 composite build 组合实际源码，编译直接取上游普通 JAR（Minecraft 26.2 不混淆，无映射）并随本仓先行构建，不复制协议或模型。

编译依赖随组合构建先行构建，不再需要先在 UI 仓打 JAR。开发运行的完整装配里，未以源码组合的仓库仍按清单读取安装产物，需事先构建。在本仓验证：

```bash
./gradlew build --offline --console=plain --no-watch-fs
python3 "scripts/check_docs.py"
env -u DISPLAY -u WAYLAND_DISPLAY LIBGL_ALWAYS_SOFTWARE=1 xvfb-run -a -s "-screen 0 1920x1100x24" ./gradlew :client:runSmoke --offline --console=plain --no-watch-fs
```

Linux 无显示环境统一清掉 `DISPLAY`、`WAYLAND_DISPLAY` 并用 Xvfb 加 Mesa 软件渲染（`LIBGL_ALWAYS_SOFTWARE=1`，llvmpipe）：26.2 客户端在 WSLg 有显示时会卡在 `glfwShowWindow`，Xvfb 下默认的 Mesa d3d12 驱动在退出时让 JVM 崩溃，Gradle 判为失败。屏幕取 1920x1100，与自适应检查最大的 1920×1080 窗口相符。离线命令要求依赖已缓存，首次构建可去掉 `--offline`。Windows 使用 `gradlew.bat`，图形桌面直接执行 `:client:runSmoke`，无需 Xvfb。开发运行统一应用 Framework 的 `scripts/full-assembly.gradle`，固定装配 Meridian 九仓（含 Progression 和 Players-Animation）及 Inventory UI、BS3D 的 client/common 安装产物，不提供安装开关。源码依赖位置与必装关系是不同概念。

本轮要求 UI checkout 已提供 `dev.kizuna.meridian.ui.api.MeridianRouteProvider`；组合构建直接编译 UI 当前源码。`local.meridian:*` 是 Framework 的本地替换键；Progression、Human、UI 与 Inventory UI 的替换键用各自工程的 group 与工程名，同样不是已发布的 Maven 坐标。

安装产物为 `client/build/libs/kizuna-meridian-human-ui-addon-client-0.1.0-SNAPSHOT.jar`。Meridian 各 Addon 按适用端整套安装；真实玩家由 Human Fabric 权威宿主提供身体快照。本包不内嵌任何依赖，`fabric.mod.json` 强制声明 `meridian_framework`、`meridian_human` 与 `meridian_ui`，UI 也强制声明 `meridian_human_ui`；Gradle 以组合工程的普通 JAR 编译 UI、Inventory UI 与 Progression，中焦面板的 `meridian_human:cultivation` 通道直接取用 Human Fabric 模组的 `HumanChannels.CULTIVATION`（字节通道类型来自 Framework Fabric 模组），人体展示包作为普通库直接依赖；共享脚本用 `modLocalRuntime` / `localRuntime` 按替换坐标或安装产物装配其他模组。开发装配不沿 composite 发布变体传递，避免其他工程重复加载当前工程的安装 JAR。缺包由 Loader 拒绝启动，客户端路线必须唯一装配且返回有效坐标。本仓仅客户端产物，不安装到专服。

`HumanMeridianRoutesTest` 使用 Human 实际模板与成品模型，验证全部人体连接有路线、四条专属连接、左右镜像、人中交汇、坐标边界、只读结果及无效绑定拒绝。旧同侧连接按实际端点展示，不迁移成新拓扑。UI 整体回归覆盖路线绘制、坏路径、缺连接和境界隐藏，不保留缺少 Human-UI 的测试或 smoke。

`runSmoke` 先创建独立整合服世界，通过真实拾取、右键和统一协议验证即时身体解锁、取消及立即完成保留进度、完整播放、OP 重置、保存重启及玩家实体替换。播放使用真实空格输入和客户端单调时间，不提供测试解锁旁路。两卷新卷在未播完时合卷，确认相应菜单仍已解锁。解锁后再打开生产内观窗口，用 Human 出生身体和真实连接上的展示在途夹具检查 GPU 光迹；看到人中光尾后，移除在途并检查残留消失。运行中世界、身体存档、画面和声音使用完整安装产物，扩散数值另由 Human 回归及 GameTest 验证。

残卷音效回归由 `ScrollAudioCheck` 观察真实 SoundManager：展开纸声不循环、正文只有一个音量 0.05 的低风声源、窗口重排不重播、Esc 立即发出停止并释放声源、完整空格加速阅读后只触发一次合拢声。`SCROLL_AUDIO_ESC_OK` 和 `SCROLL_AUDIO_COMPLETE_OK` 分别记录取消和读完的验证结果，测试只观察声音，不替正式界面执行播放或停止。

2026-10-23 复验：即时右键解锁规则与三卷独立生成背景/图标接入后，本仓构建、3 项 JUnit、完整 Xvfb 客户端 smoke 通过。`PROGRESSION_JOURNEY_OK` 与 `HUMAN_UI_SMOKE_OK` 均出现；两卷新卷在播放约 4.5 秒时关闭，菜单仍已解锁；保存重启、OP 重置和重生保留规则通过。三卷截图为 `client/build/smoke/screenshots/qi-notes-reading.png`、`gathering-reading.png`、`middle-jiao-reading.png`，属于 Linux 实际客户端画面。本轮没有更新 Windows Native 装配。

闭环必须输出 `PROGRESSION_JOURNEY_OK`，内观成功标记为 `HUMAN_UI_SMOKE_OK` 与 `client/build/smoke/human-ui-smoke-ok.txt`，截图在同目录 `screenshots/qi-notes-reading.png` 和 `screenshots/middle-jiao-*.png`。`smoke` 源集和测试用 Human 服务端依赖不进入生产 JAR，运行日志、截图和构建产物均被 Git 忽略。

2026-11-01 迁移到 Minecraft 26.2：本仓 `test build` 通过，JUnit 4 项（`HumanMeridianRoutesTest` 3、`HumanVitalityPresentationTest` 1）零失败、错误、跳过，与迁移前相同；`smoke` 源集编译通过；`check_docs.py` 通过。smoke 的帧缓冲像素检查改用 26.2 的异步回读：提交时取到已画好的上一帧，回读完成后再判定，依赖结果的下一步先等回读完成；人中光尾和红/绿关口截图改为直接保存参与判定的那一帧。三种 `runSmoke` 都依赖完整装配，而完整装配尚未迁到 26.2，本次没有运行；内观、中焦与开脉画面也尚未实看。本页其余 1.20.1 时期的结果不代表 26.2 已验证。
