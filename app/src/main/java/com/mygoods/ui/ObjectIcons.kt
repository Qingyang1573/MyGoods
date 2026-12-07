package com.mygoods.ui

import androidx.annotation.DrawableRes
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import com.mygoods.R

internal data class GoodsIcon(
    val key: String,
    val label: String,
    val group: String,
    @field:DrawableRes val artwork: Int,
)

// Keys are persisted in inventory files and backups. Labels also supply search synonyms.
internal val goodsIcons =
    listOf(
        GoodsIcon("soap", "手工皂 皂块 肥皂", "洗护", R.drawable.goods_soap),
        GoodsIcon("soap_round", "圆皂 洁面皂", "洗护", R.drawable.goods_soap_round),
        GoodsIcon("soap_cut", "切块皂 古皂 橄榄皂", "洗护", R.drawable.goods_soap_cut),
        GoodsIcon("soap_layer", "分层皂 双色皂", "洗护", R.drawable.goods_soap_layer),
        GoodsIcon("shampoo", "泵瓶 洗发水 沐浴露", "洗护", R.drawable.goods_shampoo),
        GoodsIcon("bottle", "瓶装 化妆水 饮料", "日用", R.drawable.goods_bottle),
        GoodsIcon("tooth", "牙膏 软管 护手霜", "洗护", R.drawable.goods_tooth),
        GoodsIcon("toothbrush", "牙刷", "洗护", R.drawable.goods_toothbrush),
        GoodsIcon("cream", "面霜 罐装 发膜", "美妆", R.drawable.goods_cream),
        GoodsIcon("water", "滴管 精华 精油", "美妆", R.drawable.goods_water),
        GoodsIcon("beauty", "口红 唇膏", "美妆", R.drawable.goods_beauty),
        GoodsIcon("perfume", "香水", "美妆", R.drawable.goods_perfume),
        GoodsIcon("towel", "毛巾 浴巾", "家居", R.drawable.goods_towel),
        GoodsIcon("tissue", "纸巾 抽纸", "日用", R.drawable.goods_tissue),
        GoodsIcon("candle", "蜡烛 香薰", "家居", R.drawable.goods_candle),
        GoodsIcon("clean", "喷雾 清洁剂", "洗护", R.drawable.goods_clean),
        GoodsIcon("detergent", "洗衣液 洗涤剂", "洗护", R.drawable.goods_detergent),
        GoodsIcon("pen", "笔 中性笔 钢笔", "文具", R.drawable.goods_pen),
        GoodsIcon("notebook", "笔记本 手账", "文具", R.drawable.goods_notebook),
        GoodsIcon("shirt", "T恤 衣服", "衣物", R.drawable.goods_shirt),
        GoodsIcon("sock", "袜子", "衣物", R.drawable.goods_sock),
        GoodsIcon("shoe", "运动鞋 鞋", "衣物", R.drawable.goods_shoe),
        GoodsIcon("tea_bag", "茶包 茶叶", "食品", R.drawable.goods_tea_bag),
        GoodsIcon("jar", "密封罐 食品罐", "食品", R.drawable.goods_jar),
        GoodsIcon("inventory", "物品 收纳", "家居", R.drawable.goods_inventory),
        GoodsIcon("spa", "面膜 香氛", "美妆", R.drawable.goods_spa),
        GoodsIcon("sun", "防晒", "美妆", R.drawable.goods_sun),
        GoodsIcon("laundry", "洗衣", "家居", R.drawable.goods_laundry),
        GoodsIcon("book", "书 笔记本", "文具", R.drawable.goods_book),
        GoodsIcon("cut", "剪刀", "工具", R.drawable.goods_cut),
        GoodsIcon("clip", "夹子", "文具", R.drawable.goods_clip),
        GoodsIcon("paint", "画笔 颜料", "文具", R.drawable.goods_paint),
        GoodsIcon("ruler", "尺子", "文具", R.drawable.goods_ruler),
        GoodsIcon("bag", "包 背包", "衣物", R.drawable.goods_bag),
        GoodsIcon("watch", "手表", "电子", R.drawable.goods_watch),
        GoodsIcon("phone", "手机", "电子", R.drawable.goods_phone),
        GoodsIcon("computer", "电脑", "电子", R.drawable.goods_computer),
        GoodsIcon("headphones", "耳机", "电子", R.drawable.goods_headphones),
        GoodsIcon("camera", "相机", "电子", R.drawable.goods_camera),
        GoodsIcon("cable", "线 充电器", "电子", R.drawable.goods_cable),
        GoodsIcon("battery", "电池", "电子", R.drawable.goods_battery),
        GoodsIcon("food", "食品 餐具", "食品", R.drawable.goods_food),
        GoodsIcon("coffee", "咖啡 杯子", "食品", R.drawable.goods_coffee),
        GoodsIcon("tea", "茶", "食品", R.drawable.goods_tea),
        GoodsIcon("cake", "烘焙 蛋糕", "食品", R.drawable.goods_cake),
        GoodsIcon("fruit", "水果", "食品", R.drawable.goods_fruit),
        GoodsIcon("chair", "椅子 家具", "家居", R.drawable.goods_chair),
        GoodsIcon("bed", "床 床品 毛巾", "家居", R.drawable.goods_bed),
        GoodsIcon("lamp", "灯", "家居", R.drawable.goods_lamp),
        GoodsIcon("kitchen", "厨房 冰箱", "家居", R.drawable.goods_kitchen),
        GoodsIcon("plant", "植物", "家居", R.drawable.goods_plant),
        GoodsIcon("umbrella", "伞", "日用", R.drawable.goods_umbrella),
        GoodsIcon("key", "钥匙", "日用", R.drawable.goods_key),
        GoodsIcon("tools", "工具", "工具", R.drawable.goods_tools),
        GoodsIcon("hammer", "锤子", "工具", R.drawable.goods_hammer),
        GoodsIcon("sport", "运动 球", "运动", R.drawable.goods_sport),
        GoodsIcon("fitness", "健身", "运动", R.drawable.goods_fitness),
        GoodsIcon("bike", "自行车", "运动", R.drawable.goods_bike),
        GoodsIcon("camp", "户外 露营", "运动", R.drawable.goods_camp),
        GoodsIcon("pet", "宠物", "日用", R.drawable.goods_pet),
        GoodsIcon("medicine", "药品", "日用", R.drawable.goods_medicine),
    )

private val iconsByKey = goodsIcons.associateBy(GoodsIcon::key)

/** Inventory artwork keeps its original palette in thumbnails and icon pickers. */
@Composable
internal fun ItemArtwork(key: String, modifier: Modifier = Modifier, description: String? = null) {
    val drawable = iconsByKey[key]?.artwork ?: R.drawable.goods_inventory
    Icon(painterResource(drawable), description, modifier, tint = Color.Unspecified)
}
