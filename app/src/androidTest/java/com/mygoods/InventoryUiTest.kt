package com.mygoods

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.mygoods.core.*
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class InventoryUiTest {
    @get:Rule val ui = createEmptyComposeRule()
    private lateinit var activity: ActivityScenario<MainActivity>
    private val app
        get() = ApplicationProvider.getApplicationContext<GoodsApplication>()

    @Before
    fun launch() {
        app.getSharedPreferences("usage_forecast", android.content.Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
        runBlocking {
            app.repository.load()
            app.repository.change {
                val product =
                    Product(
                        id = "soap",
                        name = "燕麦羊奶皂",
                        category = "手工皂",
                        brand = "山间作",
                        unit = "块",
                        icon = "soap",
                    )
                val batch =
                    Batch(
                        id = "batch",
                        productId = product.id,
                        quantity = 6,
                        totalCents = 12000,
                        acquired = "2026-08-10",
                        produced = "2026-08",
                    )
                Rules.acquire(
                    Inventory(),
                    product,
                    batch,
                    Piece(batchId = batch.id, costCents = null, tags = setOf("适合干皮", "燕麦")),
                )
            }
        }
        activity = ActivityScenario.launch(MainActivity::class.java)
        ui.waitUntil(10000) { ui.onAllNodesWithText("燕麦羊奶皂").fetchSemanticsNodes().isNotEmpty() }
    }

    @After
    fun close() {
        activity.close()
    }

    @Test
    fun editPersistAndReopen() {
        ui.onNodeWithText("燕麦羊奶皂").performClick()
        ui.onNodeWithContentDescription("商品操作").performClick()
        ui.onNodeWithText("编辑商品资料").performClick()
        ui.onNodeWithText("名称 *").performTextReplacement("燕麦羊奶皂·改")
        ui.onNodeWithText("保存商品资料").performClick()
        ui.waitUntil(10000) { app.repository.data.value!!.products.single().name.endsWith("改") }
        ui.onNodeWithText("燕麦羊奶皂·改").assertExists()
        activity.recreate()
        ui.onNodeWithText("燕麦羊奶皂·改").assertExists()
        ui.onNodeWithText("撤销").assertDoesNotExist()
        ui.onNodeWithContentDescription("撤销上次修改").assertDoesNotExist()
        assertEquals("燕麦羊奶皂·改", app.repository.data.value!!.products.single().name)
    }

    @Test
    fun filtersCancelAndStatsTabRetainsPeriod() {
        ui.onNodeWithText("统计").performClick()
        ui.onNodeWithText("流入与消耗").performClick()
        ui.onNodeWithText("本月").performScrollTo().performClick()
        ui.onNodeWithText("本季度").performClick()
        ui.onNodeWithText("筛选").performScrollTo().performClick()
        ui.onNodeWithText("关键词").performTextInput("不匹配")
        ui.onNodeWithContentDescription("返回").performClick()
        ui.onNodeWithText("本季度").assertExists()
        assertEquals("", app.repository.data.value!!.preferences.filter.query)
        ui.onNodeWithText("筛选").performScrollTo().performClick()
        ui.onNodeWithText("关键词").performTextInput("燕麦")
        ui.onNodeWithText("应用筛选").performClick()
        ui.waitUntil(10000) { app.repository.data.value!!.preferences.filter.query == "燕麦" }
        ui.onNodeWithText("当前持有").performScrollTo().performClick()
        ui.onNodeWithText("搜索：燕麦 ×").assertExists()
        ui.onNodeWithText("物品").performClick()
        ui.onNodeWithText("燕麦", substring = false).assertExists()
        ui.mainClock.advanceTimeBy(500)
        assertEquals("燕麦", app.repository.data.value!!.preferences.filter.query)
    }

    @Test
    fun emptyStatesLeadToRelevantActions() {
        ui.onNodeWithText("在用").performClick()
        ui.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("查看库存"))
        ui.onNodeWithText("查看库存").performClick()
        ui.onNodeWithText("燕麦羊奶皂").assertExists()

        ui.onNodeWithText("已退出").performClick()
        ui.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("全部原因"))
        ui.onNodeWithText("全部原因").performClick()
        ui.onNodeWithText(ExitReason.GIFTED.label).performClick()
        ui.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("清除筛选"))
        ui.onNodeWithText("清除筛选").performClick()
        ui.onNodeWithText("全部原因").assertExists()
        ui.onNodeWithText("查看持有物品").performScrollTo().performClick()

        runBlocking { app.repository.change { Inventory() } }
        capture("empty-inventory")
        ui.onNodeWithText("添加第一件物品").performClick()
        ui.onNodeWithText("名称 *").performTextInput("旅行水杯")
        ui.onNodeWithText("保存入库").performClick()
        ui.waitUntil(10000) { app.repository.data.value!!.products.singleOrNull()?.name == "旅行水杯" }
        ui.onNodeWithText("旅行水杯").assertExists()
    }

    @Test
    fun pendingSearchFollowsUserIntoFilters() {
        ui.onNode(hasSetTextAction() and hasText("搜索名称、品牌、标签…")).performTextReplacement("洗发")
        ui.onNodeWithTag("scope-filter").performScrollTo().performClick()
        ui.onNodeWithText("关键词").assertTextContains("洗发")
        ui.onNodeWithText("重置").performClick()
        ui.onNodeWithText("应用筛选").performClick()
        ui.onNodeWithText("燕麦羊奶皂").assertExists()
        ui.waitUntil(10000) { app.repository.data.value!!.preferences.filter == Filter() }
    }

    @Test
    fun partialActivationAndExitUpdateHoldings() {
        ui.onNodeWithText("燕麦羊奶皂").performClick()
        ui.onNodeWithText("启用", substring = false).performScrollTo().performClick()
        ui.onNodeWithText("数量").performTextReplacement("7")
        ui.onNodeWithText("启用 0 块").assertIsNotEnabled()
        ui.onNodeWithText("数量须为 1–6 的整数").assertExists()
        ui.onNodeWithText("数量").performTextReplacement("2")
        capture("batch-quantity")
        ui.onNodeWithText("启用 2 块").performClick()
        ui.onNodeWithText("确认").performClick()
        ui.waitUntil(10000) {
            app.repository.data.value!!.pieces.count { it.status == Status.ACTIVE } == 2
        }
        assertEquals(6, app.repository.data.value!!.holdings(Filter()).total.count)
        ui.onNodeWithText("用完", substring = false).performScrollTo().performClick()
        ui.onNodeWithText("用完 1 块").performClick()
        ui.onNodeWithText("确认").performClick()
        ui.waitUntil(10000) {
            app.repository.data.value!!.pieces.count { it.reason == ExitReason.USED } == 1
        }
        assertEquals(5, app.repository.data.value!!.holdings(Filter()).total.count)
    }

    @Test
    fun newAcquisitionPersistsExactCostAndProductionMonth() {
        ui.onNodeWithContentDescription("添加物品").performClick()
        assertMediaActionsAligned("添加照片")
        capture("icon-new")
        chooseRoundSoapIcon()
        ui.onNodeWithText("类别").performClick()
        ui.onNode(hasText("手工皂") and hasClickAction()).performClick()
        ui.onNodeWithText("名称 *").performTextInput("新入库香皂")
        ui.onNodeWithText("重量或体积（选填）").performScrollTo().performTextInput("120")
        ui.onNodeWithText("数量 *").performScrollTo().performTextReplacement("3")
        ui.onNodeWithText("本批总价（元）").performTextInput("100.01")
        ui.onNodeWithContentDescription("选择生产日期").performScrollTo().performClick()
        capture("date-production")
        ui.onNodeWithText("仅年月").performClick()
        if (java.time.LocalDate.now().year != 2026) {
            ui.onNodeWithText(java.time.LocalDate.now().year.toString()).performClick()
            ui.onNodeWithText("2026").performClick()
        }
        ui.onNodeWithText("9月", substring = false).performClick()
        ui.onNodeWithText("确定日期").performClick()
        ui.onNodeWithText("保存入库").performClick()
        ui.waitUntil(10000) { app.repository.data.value!!.products.size == 2 }
        val snapshot = app.repository.data.value!!
        val batch = snapshot.batches.last()
        assertEquals("soap_round", snapshot.product(batch.productId).icon)
        assertEquals("手工皂", snapshot.product(batch.productId).category)
        assertEquals("120 g", snapshot.product(batch.productId).measurement?.display)
        assertEquals(10001L, snapshot.units(batch.id).sumOf { it.costCents!! })
        assertEquals("2026-09", batch.produced)
        runBlocking { app.repository.load() }
        assertEquals(snapshot, app.repository.data.value)
        ui.onNodeWithText("撤销本次").assertDoesNotExist()
        assertEquals(2, app.repository.data.value!!.products.size)
    }

    private fun assertMediaActionsAligned(photoLabel: String) {
        val pick =
            ui.onNodeWithText("更换图标")
                .performScrollTo()
                .assertIsDisplayed()
                .getUnclippedBoundsInRoot()
        val photo = ui.onNodeWithText(photoLabel).assertIsDisplayed().getUnclippedBoundsInRoot()
        assertEquals(pick.top.value, photo.top.value, 1f)
        assertEquals(pick.bottom.value, photo.bottom.value, 1f)
        assertEquals((pick.right - pick.left).value, (photo.right - photo.left).value, 1f)
        assertTrue(pick.right < photo.left)
    }

    @Test
    fun editSizeSurvivesRecreationAppearsInListAndCanBeCleared() {
        fun openEditor() {
            ui.onNodeWithText("燕麦羊奶皂").performClick()
            ui.onNodeWithContentDescription("商品操作").performClick()
            ui.onNodeWithText("编辑商品资料").performClick()
        }
        openEditor()
        val field = ui.onNodeWithText("重量或体积（选填）")
        field.performScrollTo().performTextInput("0")
        ui.onNodeWithText("请输入大于 0 的数值").assertExists()
        field.performTextReplacement("0.125")
        ui.onNodeWithContentDescription("选择规格单位，当前为克").performScrollTo().performClick()
        ui.onNodeWithText("千克（kg）").performClick()
        activity.recreate()
        field.assertTextContains("0.125")
        ui.onNodeWithContentDescription("选择规格单位，当前为千克").assertExists()
        ui.onNodeWithText("名称 *").performScrollTo()
        capture("measurement-editor")
        ui.onNodeWithText("保存商品资料").performClick()
        ui.waitUntil(10000) {
            app.repository.data.value!!.product("soap").measurement?.display == "0.125 kg"
        }
        ui.onNodeWithContentDescription("返回").performClick()
        ui.onNode(hasText("燕麦羊奶皂") and hasText("0.125 kg", substring = true)).assertIsDisplayed()
        openEditor()
        field.performScrollTo().performTextClearance()
        ui.onNodeWithText("保存商品资料").performClick()
        ui.waitUntil(10000) { app.repository.data.value!!.product("soap").measurement == null }
        ui.onNodeWithContentDescription("返回").performClick()
        ui.onNodeWithText("0.125 kg", substring = true).assertDoesNotExist()
    }

    private fun chooseRoundSoapIcon() {
        ui.onNodeWithText("更换图标").performScrollTo().performClick()
        ui.onNodeWithContentDescription("圆皂 洁面皂").performScrollTo().performClick()
    }

    @Test
    fun restockSavesSharedIconTogetherWithTheNewBatch() {
        val original = app.repository.data.value!!
        ui.onNodeWithText("燕麦羊奶皂").performClick()
        ui.onNodeWithText("再入库").performClick()
        ui.onNodeWithText("更换图标").assertIsDisplayed()
        capture("icon-restock")
        chooseRoundSoapIcon()
        ui.onNodeWithContentDescription("返回").performClick()
        assertEquals(original, app.repository.data.value)
        ui.onNodeWithContentDescription("返回").performClick()
        ui.onNodeWithContentDescription("添加物品").performClick()
        ui.onNodeWithText("名称 *").performTextInput("燕麦")
        ui.onNodeWithText("复用 燕麦羊奶皂 · 山间作 · 块").performScrollTo().performClick()
        chooseRoundSoapIcon()
        activity.recreate()
        ui.onNodeWithText("更换图标").performScrollTo().performClick()
        ui.onNodeWithContentDescription("圆皂 洁面皂").assertIsSelected().performClick()
        ui.onNodeWithText("数量 *").performScrollTo().performTextReplacement("0")
        ui.onNodeWithText("保存入库").performClick()
        ui.onNodeWithText("数量须为 1–10000 的整数").assertExists()
        assertEquals(original, app.repository.data.value)
        ui.onNodeWithText("数量 *").performScrollTo().performTextReplacement("2")
        ui.onNodeWithText("保存入库").performClick()
        ui.waitUntil(10000) { app.repository.data.value!!.batches.size == 2 }
        runBlocking { app.repository.load() }
        val saved = app.repository.data.value!!
        assertEquals(original.products.single().withIcon("soap_round"), saved.products.single())
        assertEquals(original.pieces, saved.units("batch"))
        assertEquals(2, saved.units(saved.batches.last().id).size)
    }

    @Test
    fun restockReturnsToSameProductAndEditorHasNoUndo() {
        ui.onNodeWithText("燕麦羊奶皂").performClick()
        ui.onNodeWithText("再入库").performClick()
        ui.onNodeWithContentDescription("返回").performClick()
        ui.onNodeWithContentDescription("商品操作").performClick()
        ui.onNodeWithText("编辑商品资料").performClick()
        ui.onNodeWithText("撤销").assertDoesNotExist()
        ui.onNodeWithContentDescription("返回").performClick()
        ui.onNodeWithContentDescription("商品操作").assertExists()
    }

    @Test
    fun capturePhoneLayouts() {
        val monthStart = java.time.LocalDate.now().withDayOfMonth(1)
        runBlocking {
            app.repository.change { before ->
                val acquired = monthStart.minusMonths(2).toString()
                val base = before.batches.single().copy(acquired = acquired, produced = null)
                val activeIds = before.units(base.id).take(2).map { it.id }.toSet()
                var snapshot =
                    Rules.transition(
                        Rules.editBatch(before, base),
                        base.id,
                        activeIds,
                        Status.ACTIVE,
                        acquired,
                    )
                snapshot =
                    Rules.transition(
                        snapshot,
                        base.id,
                        setOf(activeIds.first()),
                        Status.OUT,
                        monthStart.minusMonths(1).toString(),
                        ExitReason.USED,
                    )
                listOf(
                        Product(
                            name = "活性炭皂",
                            category = "手工皂",
                            brand = "朴物",
                            unit = "块",
                            icon = "soap",
                            measurement = Measurement("85", MeasurementUnit.GRAM),
                        ),
                        Product(
                            name = "橄榄古皂",
                            category = "手工皂",
                            brand = "山间作",
                            unit = "块",
                            icon = "soap",
                            measurement = Measurement("120", MeasurementUnit.GRAM),
                        ),
                        Product(
                            name = "氨基酸洗发水 · 无香型家庭补充装",
                            category = "洗护",
                            brand = "日常",
                            unit = "瓶",
                            icon = "shampoo",
                            measurement = Measurement("750", MeasurementUnit.MILLILITER),
                        ),
                        Product(
                            name = "黑色中性笔",
                            category = "文具",
                            brand = "三木",
                            unit = "支",
                            icon = "pen",
                        ),
                        Product(
                            name = "纯棉毛巾",
                            category = "家居",
                            brand = "织物社",
                            unit = "条",
                            icon = "towel",
                        ),
                    )
                    .forEachIndexed { index, p ->
                        val b =
                            Batch(
                                productId = p.id,
                                quantity = index + 1,
                                totalCents = (index + 1) * 2700L,
                                acquired = monthStart.minusMonths((index % 2).toLong()).toString(),
                            )
                        snapshot =
                            Rules.acquire(
                                snapshot,
                                p,
                                b,
                                Piece(batchId = b.id, costCents = null, tags = setOf("日常", "喜欢")),
                            )
                    }
                snapshot
            }
        }
        ui.waitForIdle()
        val row = ui.onNode(hasText("橄榄古皂") and hasClickAction())
        val bounds = row.getUnclippedBoundsInRoot()
        val rowDp = (bounds.bottom - bounds.top).value
        val fontScale = app.resources.configuration.fontScale.coerceAtLeast(1f)
        assertTrue("Compact item row was $rowDp dp", rowDp in 48f..(54f * fontScale))
        val categoryBounds = ui.onNodeWithTag("scope-category").fetchSemanticsNode().boundsInRoot
        val filterBounds = ui.onNodeWithTag("scope-filter").fetchSemanticsNode().boundsInRoot
        assertEquals(categoryBounds.top, filterBounds.top, 1f)
        assertEquals(categoryBounds.height, filterBounds.height, 1f)
        capture("home-light")
        ui.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("黑色中性笔"))
        ui.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("库存 4 · 在用 1"))
        capture("compact-list")
        val longName = "氨基酸洗发水 · 无香型家庭补充装"
        ui.onNode(hasScrollToIndexAction()).performScrollToNode(hasText(longName))
        ui.onNode(hasText(longName) and hasText("750 mL", substring = true)).assertIsDisplayed()
        val measured = ui.onNode(hasText(longName) and hasClickAction()).getUnclippedBoundsInRoot()
        val plain = ui.onNode(hasText("燕麦羊奶皂") and hasClickAction()).getUnclippedBoundsInRoot()
        assertEquals((plain.bottom - plain.top).value, (measured.bottom - measured.top).value, 1f)
        ui.onNodeWithText(longName).performClick()
        ui.onNodeWithText(longName).assertIsDisplayed()
        ui.onNodeWithContentDescription("返回").performClick()
        ui.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("名称排序"))
        ui.onNodeWithText("名称排序").performClick()
        ui.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("生产 未知"))
        ui.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("生产日期 ↑"))
        ui.onNodeWithText("生产日期 ↑").performClick()
        ui.onNodeWithText("统计").performClick()
        ui.waitForIdle()
        capture("stats-light")
        ui.onNodeWithText("构成明细").performScrollTo()
        capture("stats-composition")
        ui.onNodeWithText("流入与消耗").performScrollTo().performClick()
        ui.onNodeWithText("本月").performScrollTo().performClick()
        ui.onNodeWithText("本年").performClick()
        ui.onNodeWithText("计量单位").performScrollTo().performClick()
        ui.onNode(hasText("瓶", substring = false) and hasClickAction()).performClick()
        ui.onNodeWithText("瓶", substring = false).assertExists()
        ui.onNodeWithText("计量单位").performScrollTo().performClick()
        ui.onNode(hasText("块", substring = false) and hasClickAction()).performClick()
        if (monthStart.monthValue > 3) {
            ui.onNodeWithContentDescription("上一组月份").performScrollTo().performClick()
            ui.onNodeWithContentDescription("下一组月份").assertIsEnabled().performClick()
            ui.onNodeWithContentDescription("下一组月份").assertIsNotEnabled()
        }
        ui.onNodeWithText("${monthStart.year} 年 ${monthStart.monthValue} 月").performScrollTo()
        capture("stats-trend")
        ui.onNodeWithText("当前持有").performScrollTo().performClick()
        ui.onNodeWithText("全部类别").performScrollTo().performClick()
        ui.onNode(hasText("手工皂", substring = false) and hasClickAction()).performClick()
        ui.waitUntil(10000) { app.repository.data.value!!.preferences.filter.category == "手工皂" }
        ui.onNodeWithText("品牌构成").assertExists()
        ui.waitForIdle()
        capture("stats-brands")
        ui.onNodeWithText("成本占比").performScrollTo().performClick()
        ui.onNodeWithText("平均单价").performClick()
        ui.onNodeWithText("构成明细").performScrollTo()
        capture("stats-averages")
        ui.onNodeWithText("流入与消耗").performScrollTo().performClick()
        ui.onNodeWithText("补货参考 / 手工皂").performScrollTo()
        ui.onNodeWithText("标签按当前标签筛选，历史标签修改可能改变筛选结果；一件物品命中多个标签仍只计算一次。").performScrollTo()
        capture("restock-light")
    }

    @Test
    fun usageForecastPredictsRunOutDateAndKeepsPlan() {
        val before = runBlocking {
            app.repository.change {
                Rules.editProduct(
                    it,
                    it.product("soap").copy(measurement = Measurement("100", MeasurementUnit.GRAM)),
                )
            }
            app.repository.data.value!!
        }
        val today = java.time.LocalDate.now()
        fun date(days: Long) = com.mygoods.ui.forecastDate(today.plusDays(days - 1))
        ui.onNodeWithText("统计").performClick()
        ui.onNodeWithText("流入与消耗").performClick()
        // 6 × 100 g at the default 2 g bath and 2 × 0.5 g face wash a day.
        ui.onNodeWithText(date(200)).performScrollTo().assertIsDisplayed()
        ui.onNodeWithText("还可用 200 天", substring = true).assertExists()
        capture("usage-forecast")
        ui.onNodeWithText("洗澡").performScrollTo().performClick()
        ui.onNodeWithText("间隔天数").performTextReplacement("2")
        ui.onNodeWithText("每 2 天 1 次，平均每天 1 g").assertExists()
        capture("usage-forecast-edit")
        ui.onNodeWithText("保存").performClick()
        ui.onNodeWithText(date(300)).performScrollTo().assertIsDisplayed()
        ui.onNodeWithText("添加用途").performScrollTo().performClick()
        ui.onNodeWithText("用途").performTextInput("洗手")
        ui.onNodeWithText("每次用量").performTextInput("1")
        ui.onNodeWithText("保存").performClick()
        ui.onNodeWithText(date(200)).performScrollTo().assertIsDisplayed()
        activity.recreate()
        ui.onNodeWithText(date(200)).performScrollTo().assertIsDisplayed()
        ui.onNodeWithText("洗手").performScrollTo().performClick()
        ui.onNodeWithText("删除").performClick()
        ui.onNodeWithText(date(300)).performScrollTo().assertIsDisplayed()
        assertEquals(before, app.repository.data.value)
    }

    @Test
    fun notesAreWrittenFromDetailAndOnlyChangeOnePiece() {
        val original = app.repository.data.value!!.pieces
        fun others(id: String) = app.repository.data.value!!.pieces.filter { it.id != id }
        ui.onNodeWithText("燕麦羊奶皂").performClick()
        ui.onNodeWithText("写备注").performScrollTo().performClick()
        ui.onNodeWithText("使用感受").performTextInput("起泡细腻，洗后不紧绷")
        capture("note-dialog")
        ui.onNodeWithText("保存").performClick()
        ui.waitUntil(10000) { app.repository.data.value!!.pieces[0].note == "起泡细腻，洗后不紧绷" }
        assertEquals(original.drop(1), others(original[0].id))
        ui.onNodeWithText("起泡细腻，洗后不紧绷").performScrollTo().assertIsDisplayed()
        capture("notes-section")
        ui.onNodeWithText("起泡细腻，洗后不紧绷").performClick()
        ui.onNodeWithText("使用感受").performTextReplacement("香味偏淡")
        ui.onNodeWithText("保存").performClick()
        ui.waitUntil(10000) { app.repository.data.value!!.pieces[0].note == "香味偏淡" }
        val list = ui.onNode(hasScrollToIndexAction())
        list.performScrollToNode(hasText("展开 6 件"))
        ui.onNodeWithText("展开 6 件").performClick()
        list.performScrollToNode(hasText("添加备注"))
        ui.onAllNodesWithText("添加备注")[0].performClick()
        ui.onNodeWithText("使用感受").performTextInput("第二块更软")
        ui.onNodeWithText("保存").performClick()
        ui.waitUntil(10000) { app.repository.data.value!!.pieces[1].note == "第二块更软" }
        val saved = app.repository.data.value!!.pieces
        assertEquals(original.drop(2), saved.drop(2))
        assertEquals(original[1].history.size + 1, saved[1].history.size)
        activity.recreate()
        list.performScrollToNode(hasText("第二块更软"))
        ui.onAllNodesWithText("第二块更软")[0].assertIsDisplayed()
    }

    @Test
    fun tagRenameMergeAndDeleteKeepItems() {
        ui.onNodeWithText("管理").performClick()
        ui.onNodeWithText("标签").performClick()
        ui.onAllNodesWithText("编辑")[0].performClick()
        ui.onNodeWithText("名称").performTextReplacement("适合干皮")
        ui.onNodeWithText("保存").performClick()
        ui.onNodeWithText("确认").performClick()
        ui.waitUntil(10000) { app.repository.data.value!!.tags.size == 1 }
        assertEquals(6, app.repository.data.value!!.pieces.size)
        ui.onNodeWithText("删除").performClick()
        ui.onNodeWithText("确认").performClick()
        ui.waitUntil(10000) { app.repository.data.value!!.tags.isEmpty() }
        assertEquals(6, app.repository.data.value!!.pieces.size)
    }

    @Test
    fun zeroCostAndEmptyChartsStayUsable() {
        runBlocking {
            app.repository.change {
                Rules.editBatch(it, it.batches.single().copy(totalCents = null))
            }
        }
        ui.onNodeWithText("统计").performClick()
        ui.onNodeWithText("当前物品均未记价，可切换件数查看构成。").performScrollTo().assertIsDisplayed()
        runBlocking {
            app.repository.change { Rules.editBatch(it, it.batches.single().copy(totalCents = 0)) }
        }
        ui.onNodeWithText("当前已记成本为 0，暂无金额构成。可切换件数查看。").performScrollTo().assertExists()
        ui.onNodeWithText("成本占比").performScrollTo().performClick()
        ui.onNodeWithText("件数占比").performClick()
        ui.onNodeWithText("100.0%").performScrollTo().assertExists()
        ui.onNodeWithText("筛选").performScrollTo().performClick()
        ui.onNodeWithText("关键词").performTextInput("不存在的名称")
        ui.onNodeWithText("应用筛选").performClick()
        ui.onNodeWithText("当前筛选下没有持有物品").performScrollTo().assertExists()
    }

    @Test
    fun datePickerPreservesPrecisionCancelAndUnknown() {
        ui.onNodeWithText("燕麦羊奶皂").performClick()
        ui.onNode(hasScrollToIndexAction()).performScrollToNode(hasTestTag("batch-menu-batch"))
        ui.onNodeWithTag("batch-menu-batch").performScrollTo().performClick()
        ui.onNodeWithText("编辑批次").performClick()
        ui.onNodeWithContentDescription("选择生产日期").performScrollTo().performClick()
        ui.onNodeWithText("7月", substring = false).performClick()
        val modeBottom = ui.onNodeWithText("仅年月").fetchSemanticsNode().boundsInRoot.bottom
        val headingTop = ui.onNodeWithText("选择生产年月").fetchSemanticsNode().boundsInRoot.top
        assertTrue("Month heading overlaps precision controls", headingTop >= modeBottom)
        capture("date-month")
        ui.onNode(hasText("取消") and hasAnyAncestor(isDialog())).performClick()
        ui.onNodeWithText("2026-08", substring = false).assertExists()
        ui.onNodeWithContentDescription("选择生产日期").performScrollTo().performClick()
        ui.onNodeWithText("7月", substring = false).performClick()
        ui.onNodeWithText("确定日期").performClick()
        ui.onNodeWithContentDescription("选择持有日").performScrollTo().performClick()
        ui.onNodeWithContentDescription("2026-08-11").performClick()
        capture("date-calendar")
        ui.onNodeWithText("确定日期").performClick()
        ui.onNodeWithText("2026-08-11", substring = false).assertExists()
        ui.onNodeWithContentDescription("选择持有日").performScrollTo().performClick()
        ui.onNodeWithText("设为未知").performClick()
        ui.onNodeWithText("保存批次").performClick()
        ui.waitUntil(10000) { app.repository.data.value!!.batches.single().acquired == null }
        assertEquals("2026-07", app.repository.data.value!!.batches.single().produced)
        ui.onNode(hasScrollToIndexAction()).performScrollToNode(hasTestTag("batch-menu-batch"))
        ui.onNodeWithTag("batch-menu-batch").performScrollTo().performClick()
        ui.onNodeWithText("编辑批次").performClick()
        ui.onNodeWithContentDescription("选择持有日").performScrollTo().performClick()
        ui.onNodeWithText("确定日期").performClick()
        ui.onNodeWithText("保存批次").performClick()
        ui.waitUntil(10000) {
            app.repository.data.value!!.batches.single().acquired ==
                java.time.LocalDate.now().toString()
        }
        assertEquals("2026-07", app.repository.data.value!!.batches.single().produced)
    }

    @Test
    fun objectIconSelectionPersists() {
        val photo = runBlocking {
            val bitmap =
                android.graphics.Bitmap.createBitmap(4, 4, android.graphics.Bitmap.Config.ARGB_8888)
            val bytes = java.io.ByteArrayOutputStream()
            bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, bytes)
            bitmap.recycle()
            val name = app.repository.importPhoto(bytes.toByteArray().inputStream())
            app.repository.change { Rules.editProduct(it, it.product("soap").copy(photo = name)) }
            name
        }
        ui.onNodeWithText("燕麦羊奶皂").performClick()
        ui.onNodeWithContentDescription("商品操作").performClick()
        ui.onNodeWithText("编辑商品资料").performClick()
        assertMediaActionsAligned("更换照片")
        capture("icon-edit")
        ui.onNodeWithText("更换图标").performClick()
        capture("object-icons")
        val icon = app.packageManager.getApplicationIcon(app.packageName)
        val bitmap =
            android.graphics.Bitmap.createBitmap(432, 432, android.graphics.Bitmap.Config.ARGB_8888)
        icon.setBounds(0, 0, 432, 432)
        icon.draw(android.graphics.Canvas(bitmap))
        java.io.File(app.getExternalFilesDir(null), "screenshots/app-icon.png").outputStream().use {
            bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
        }
        bitmap.recycle()
        ui.onNodeWithText("搜索图标").performTextInput("圆皂")
        ui.onNodeWithContentDescription("圆皂 洁面皂").performClick()
        ui.onNodeWithText("保存商品资料").performClick()
        ui.waitUntil(10000) { app.repository.data.value!!.products.single().icon == "soap_round" }
        activity.recreate()
        assertEquals("soap_round", app.repository.data.value!!.products.single().icon)
        val saved = app.repository.data.value!!.product("soap")
        assertEquals(photo, saved.photo)
        assertNull(saved.displayedPhoto)
        ui.onNodeWithContentDescription("商品操作").performClick()
        ui.onNodeWithText("编辑商品资料").performClick()
        ui.onNodeWithText("使用已存照片").performScrollTo().performClick()
        ui.onNodeWithText("保存商品资料").performClick()
        ui.waitUntil(10000) { app.repository.data.value!!.product("soap").displayedPhoto == photo }
        ui.onNodeWithContentDescription("撤销上次修改").assertDoesNotExist()
    }

    @Test
    fun tabSwitchesKeepHeaderPositionAndSaveLatestPreferences() {
        val before = ui.onNodeWithText("我的物品").fetchSemanticsNode().boundsInRoot
        lateinit var model: com.mygoods.ui.GoodsViewModel
        activity.onActivity {
            model =
                androidx.lifecycle.ViewModelProvider(it)[com.mygoods.ui.GoodsViewModel::class.java]
        }
        ui.runOnIdle { model.busy.value = true }
        ui.onNodeWithTag("operation-progress").assertExists()
        assertEquals(before, ui.onNodeWithText("我的物品").fetchSemanticsNode().boundsInRoot)
        // Preferences must remain responsive even while an unrelated operation is busy.
        for (view in listOf("库存", "在用", "已退出", "持有")) {
            ui.onNodeWithText(view, substring = false).performClick()
            ui.waitUntil(10000) { app.repository.data.value!!.preferences.view == view }
            assertEquals(before, ui.onNodeWithText("我的物品").fetchSemanticsNode().boundsInRoot)
        }
        ui.runOnIdle { model.busy.value = false }
        ui.onNodeWithTag("operation-progress").assertDoesNotExist()
        ui.runOnIdle {
            model.preferences { it.copy(view = "库存") }
            model.preferences { it.copy(sortProduction = true) }
            model.preferences { it.copy(view = "在用") }
        }
        ui.waitUntil(10000) {
            app.repository.data.value!!.preferences.view == "在用" &&
                app.repository.data.value!!.preferences.sortProduction
        }
        ui.onNodeWithTag("operation-progress").assertDoesNotExist()
        activity.recreate()
        assertEquals("在用", app.repository.data.value!!.preferences.view)
    }

    @Test
    fun dailyCostMatchesStatisticsDetailsAndExitedPeriod() {
        val today = java.time.LocalDate.now()
        runBlocking {
            app.repository.change { original ->
                val batch = original.batches.single()
                val ids = original.pieces.map { it.id }
                var changed =
                    Rules.transition(
                        original,
                        batch.id,
                        ids.take(2).toSet(),
                        Status.ACTIVE,
                        today.minusDays(9).toString(),
                    )
                changed =
                    Rules.transition(
                        changed,
                        batch.id,
                        setOf(ids[1]),
                        Status.OUT,
                        today.toString(),
                        ExitReason.USED,
                    )
                changed
            }
        }
        ui.onNodeWithText("统计").performClick()
        ui.onNodeWithText("日均持有成本", substring = false).performScrollTo().assertExists()
        ui.onNodeWithText("¥2.00 / 天", substring = false).assertExists()
        ui.onNodeWithText("日均持有成本", substring = false).performClick()
        ui.onNodeWithText("1 件可计算", substring = true).performScrollTo().assertIsDisplayed()
        capture("daily-cost-stats")
        ui.onNodeWithText("流入与消耗").performScrollTo().performClick()
        ui.onNodeWithText("退出时日均持有成本").performScrollTo().assertExists()
        ui.onNodeWithText("¥2.00 / 天", substring = false).assertExists()
        ui.onNodeWithText("物品", substring = false).performClick()
        ui.onNodeWithText("燕麦羊奶皂").performClick()
        ui.onNodeWithText("日均持有成本", substring = false).performScrollTo().assertExists()
        ui.onNodeWithText("¥2.00 / 天", substring = false).assertExists()
        ui.onNodeWithText("日均持有成本", substring = false).performClick()
        ui.onNodeWithText("已退出：¥2.00 / 天").assertExists()
        capture("daily-cost-detail")
        ui.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("展开 6 件"))
        ui.onNodeWithText("展开 6 件").performScrollTo().performClick()
        ui.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("10 天 · 截至今天"))
        ui.onNodeWithText("10 天 · 截至今天").assertIsDisplayed()
        ui.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("10 天 · 截至退出日"))
        ui.onNodeWithText("10 天 · 截至退出日").assertIsDisplayed()
    }

    @Test
    fun detailsMenuTargetsTheChosenBatchAndDeletionCanBeCancelled() {
        val original = app.repository.data.value!!.units("batch")
        val later = Batch(id = "later", productId = "soap", quantity = 1)
        runBlocking {
            app.repository.change {
                Rules.acquire(
                    it,
                    it.product("soap"),
                    later,
                    Piece(batchId = later.id, costCents = null),
                )
            }
        }
        ui.onNodeWithText("燕麦羊奶皂").performClick()
        val list = ui.onNode(hasScrollToIndexAction())
        val menu = ui.onNodeWithTag("batch-menu-later")
        list.performScrollToNode(hasTestTag("batch-menu-later"))
        menu.performScrollTo().performClick()
        ui.onNodeWithText("其他退出").performClick()
        ui.onNodeWithText("赠送 1 块").performClick()
        ui.onNodeWithText("确认").performClick()
        ui.waitUntil(10000) {
            app.repository.data.value!!.units("later").single().status == Status.OUT
        }
        assertEquals(original, app.repository.data.value!!.units("batch"))
        list.performScrollToNode(hasTestTag("batch-menu-later"))
        menu.performScrollTo().performClick()
        ui.onNodeWithText("其他退出").assertDoesNotExist()
        ui.onNodeWithText("编辑批次").performClick()
        ui.onNodeWithContentDescription("返回").performClick()
        ui.onNodeWithContentDescription("商品操作").performClick()
        ui.onNodeWithText("删除误录的商品").performClick()
        ui.onNodeWithText("2 个批次、7 件物品", substring = true).assertExists()
        ui.onNodeWithText("取消").performClick()
        assertEquals(2, app.repository.data.value!!.batches.size)
    }

    @Test
    fun largeBatchPreservesManualSelectionAcrossRecreation() {
        runBlocking {
            app.repository.change { Rules.editBatch(it, it.batches.single().copy(quantity = 500)) }
        }
        val lastId = app.repository.data.value!!.pieces.last().id
        ui.onNodeWithText("燕麦羊奶皂").performClick()
        val list = ui.onNode(hasScrollToIndexAction())
        list.performScrollToNode(hasText("启用"))
        ui.onNodeWithText("启用").performScrollTo().performClick()
        list.performScrollToNode(hasText("逐件选择"))
        ui.onNodeWithText("逐件选择").performClick()
        list.performScrollToKey(lastId)
        ui.onNodeWithContentDescription("选择第 500 件").performClick()
        activity.recreate()
        list.performScrollToKey(lastId)
        ui.onNodeWithContentDescription("选择第 500 件").assertIsOn()
        ui.onNodeWithText("启用 2 块").performClick()
        ui.onNodeWithText("确认").performClick()
        ui.waitUntil(10000) { app.repository.data.value!!.pieces.last().status == Status.ACTIVE }
        assertEquals(2, app.repository.data.value!!.pieces.count { it.status == Status.ACTIVE })
        list.performScrollToNode(hasText("展开 500 件"))
        ui.onNodeWithText("展开 500 件").performScrollTo().performClick()
        list.performScrollToKey("piece-$lastId")
        ui.onNodeWithTag("edit-piece-$lastId").performScrollTo().performClick()
        ui.onNodeWithText("第 500 件 · 燕麦羊奶皂").assertExists()
        ui.onNodeWithContentDescription("返回").performClick()
        ui.onNodeWithTag("edit-piece-$lastId").assertExists()
    }

    @Test
    fun individualPieceStateAndBatchNumbersStayIndependent() {
        val original = app.repository.data.value!!.pieces
        val target = original[2]
        fun otherPieces() = app.repository.data.value!!.pieces.filter { it.id != target.id }
        fun expandSelection() {
            ui.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("逐件选择"))
            ui.onNodeWithText("逐件选择").performClick()
        }
        fun revealPiece(number: Int) {
            ui.onNode(hasScrollToIndexAction())
                .performScrollToNode(hasContentDescription("选择第 $number 件"))
        }
        fun action(label: String) {
            ui.onNode(hasScrollToIndexAction())
                .performScrollToNode(hasText(label, substring = false))
            ui.onNodeWithText(label, substring = false).performScrollTo().performClick()
        }
        ui.onNodeWithText("燕麦羊奶皂").performClick()
        capture("detail-overview")
        ui.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("展开 6 件"))
        ui.onNodeWithText("展开 6 件").performScrollTo()
        val activate = ui.onNodeWithText("启用").fetchSemanticsNode().boundsInRoot
        val finish = ui.onNodeWithText("用完").fetchSemanticsNode().boundsInRoot
        assertEquals(activate.top, finish.top, 1f)
        assertEquals(activate.bottom, finish.bottom, 1f)
        assertEquals(activate.width, finish.width, 1f)
        capture("detail-actions")
        action("启用")
        expandSelection()
        revealPiece(1)
        ui.onNodeWithContentDescription("选择第 1 件").performScrollTo().performClick()
        revealPiece(3)
        ui.onNodeWithContentDescription("选择第 3 件").performScrollTo().performClick()
        ui.onNodeWithText("启用 1 块").performClick()
        ui.onNodeWithText("确认").performClick()
        ui.waitUntil(10000) { app.repository.data.value!!.pieces[2].status == Status.ACTIVE }
        assertEquals(original.filter { it.id != target.id }, otherPieces())
        action("启用")
        expandSelection()
        revealPiece(4)
        ui.onNodeWithContentDescription("选择第 3 件").assertDoesNotExist()
        ui.onNodeWithContentDescription("选择第 4 件").assertExists()
        capture("batch-piece-numbers")
        ui.onNodeWithContentDescription("返回").performClick()
        action("用完")
        expandSelection()
        revealPiece(3)
        ui.onNodeWithContentDescription("选择第 3 件").assertIsOn()
        ui.onNodeWithText("用完 1 块").performClick()
        ui.onNodeWithText("确认").performClick()
        ui.waitUntil(10000) { app.repository.data.value!!.pieces[2].status == Status.OUT }
        assertEquals(original.filter { it.id != target.id }, otherPieces())
        action("展开 6 件")
        ui.onNode(hasScrollToIndexAction())
            .performScrollToNode(hasTestTag("edit-piece-${target.id}"))
        ui.onNodeWithTag("edit-piece-${target.id}").performScrollTo()
        capture("detail-piece")
        ui.onNodeWithTag("edit-piece-${target.id}").performClick()
        ui.onNodeWithText("第 3 件 · 燕麦羊奶皂").assertExists()
        capture("individual-state-editor")
        chooseRoundSoapIcon()
        ui.onNodeWithText("已退出", substring = false).performScrollTo().performClick()
        ui.onNodeWithText("库存中", substring = false).performClick()
        ui.onNodeWithText("保存记录").performClick()
        ui.waitUntil(10000) { app.repository.data.value!!.pieces[2].status == Status.STOCK }
        ui.onNodeWithTag("edit-piece-${target.id}").assertExists()
        runBlocking { app.repository.load() }
        assertEquals("soap_round", app.repository.data.value!!.product("soap").icon)
        val corrected = app.repository.data.value!!.pieces[2]
        assertNull(corrected.activated)
        assertNull(corrected.exited)
        assertNull(corrected.reason)
        assertEquals(original.filter { it.id != target.id }, otherPieces())
        assertTrue(corrected.history.size > target.history.size)
    }

    private fun capture(name: String) {
        ui.waitForIdle()
        val bitmap =
            androidx.test.platform.app.InstrumentationRegistry.getInstrumentation()
                .uiAutomation
                .takeScreenshot()
        val directory =
            java.io.File(app.getExternalFilesDir(null), "screenshots").apply { mkdirs() }
        java.io.File(directory, "$name.png").outputStream().use {
            bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
        }
        bitmap.recycle()
    }
}
