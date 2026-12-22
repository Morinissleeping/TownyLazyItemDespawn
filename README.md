# LazyItemDespawn

修复 Purpur 服务器里掉落物无限堆积、TPS 越来越低的问题。

> Dropped items never despawn in chunks that tick blocks but not entities, so
> unattended farms pile them up until TPS collapses. This Purpur plugin lets
> them despawn on the normal schedule.

## 你是不是遇到了这个问题

- 0 人在线，TPS 还是越来越低
- 重启后好一阵，然后又变卡
- spark 里漏斗占比很高，某几个区块有成千上万个掉落物
- 反正我遇到过

## 安装

1. 编译出 jar（见下文，仓库里不提供成品），放进 `plugins/`
2. 重启服务器

没有配置项，也不保存任何数据。想撤掉，删除 jar 再重启即可。

## 效果

每 tick 产出 1 个掉落物时，区块里的掉落物数量：

| 运行时长 | 不装 | 装上 |
|---|---|---|
| 4,000 tick | 4,003 | 4,002 |
| 8,000 tick | 8,003 | 5,983 |
| 14,000 tick | 14,003，还在涨 | 5,983，不再增长 |

已测试：Purpur 1.21.11、26.4.1。

## 注意

- 玩家模拟距离最外圈的掉落物也会开始计时，包括死亡掉落。
- 不会停掉机器，也不会取消区块加载。

## 原理

有些区块只运行方块、不运行实体，例如紧挨着被强加载区块的那一圈。活塞和漏斗
照常工作，掉落物的消失计时却是停的。

插件每 20 tick 补上缺掉的计时，到时间后由服务端自己的逻辑清除：

- 遵守 `item-despawn-rate` 和 `alt-item-despawn-rate`
- 照常触发 `ItemDespawnEvent`，其他插件可以取消
- 不碰设为永不消失的掉落物，`/tick freeze` 期间不计时

## 和 Towny 的关系

Towny 的 `revertunclaim` 还原废弃领地时，会长时间加载区块，容易触发这个问题。
插件不依赖 Towny，其他原因造成的同样有效。

## 编译

需要 JDK 21 和 Maven。成品在 `target/` 里。

```bash
mvn package
```

## 其他
你应该知道这是Opus 5.6制作的吧？

## 许可证

[WTFPL](LICENSE) 或 [MIT-0](LICENSE-MIT-0)，任选其一。不附带任何担保。
