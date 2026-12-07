@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.foundation.layout.ExperimentalLayoutApi::class,
)

package com.mygoods.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mygoods.R
import com.mygoods.core.*
import kotlinx.coroutines.flow.collectLatest

@Composable
fun GoodsApp(model: GoodsViewModel) {
    val data by model.data.collectAsStateWithLifecycle()
    val busy by model.busy.collectAsStateWithLifecycle()
    val error by model.loadError.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableStateOf("物品") }
    var route by rememberSaveable { mutableStateOf("main") }
    var returnRoute by rememberSaveable { mutableStateOf("main") }
    // Keep the open batch and scroll position for a detail visit, including its editors.
    val detailState = key(route == "main") { rememberSaveableStateHolder() }
    val isForm = route.startsWith("add:") || route.startsWith("edit") || route.startsWith("action:")
    val snackbar = remember { SnackbarHostState() }
    val mainState = rememberSaveableStateHolder()
    LaunchedEffect(model) {
        model.notices.collectLatest { notice ->
            snackbar.showSnackbar(notice.text, withDismissAction = true)
        }
    }
    LaunchedEffect(route) {
        if (
            route.startsWith("action:") ||
                route.startsWith("edit") ||
                route.startsWith("add:") ||
                route == "filters"
        ) {
            snackbar.currentSnackbarData?.dismiss()
        }
    }

    fun back() {
        route =
            if (route.startsWith("add:") || route == "filters") returnRoute
            else if (
                route.startsWith("editProduct:") ||
                    route.startsWith("editBatch:") ||
                    route.startsWith("editPiece:") ||
                    route.startsWith("action:")
            ) {
                val id = route.substringAfter(":").substringBefore(":")
                val productId =
                    when {
                        route.startsWith("editBatch:") || route.startsWith("action:") ->
                            data?.batches?.find { it.id == id }?.productId
                        route.startsWith("editPiece:") ->
                            data
                                ?.pieces
                                ?.find { it.id == id }
                                ?.let { data?.batch(it.batchId)?.productId }
                        else -> id
                    }
                productId?.let { "detail:$it" } ?: "main"
            } else "main"
    }
    BackHandler(route != "main") { back() }
    Scaffold(
        modifier = Modifier.background(MaterialTheme.colorScheme.background).statusBarsPadding(),
        topBar = {
            if (route != "main")
                TopAppBar(
                    title = {
                        Text(
                            when {
                                route == "filters" -> "筛选"
                                route == "add:" -> "物品入库"
                                route.startsWith("add:") -> "再次入库"
                                route.startsWith("editProduct:") -> "编辑商品资料"
                                route.startsWith("editBatch:") -> "编辑批次"
                                route.startsWith("editPiece:") -> "编辑单件"
                                route.startsWith("action:") ->
                                    when (route.substringAfterLast(":")) {
                                        "activate" -> "启用物品"
                                        "finish" ->
                                            data
                                                ?.batches
                                                ?.find { it.id == route.split(":")[1] }
                                                ?.let { data?.product(it.productId)?.kind }
                                                .let { if (it == Kind.DURABLE) "标记退役" else "标记用完" }
                                        else -> "其他方式退出"
                                    }
                                route.startsWith("catalog:") ->
                                    runCatching { Catalog.valueOf(route.substringAfter(":")).label }
                                        .getOrDefault("常用资料")
                                else -> "物品详情"
                            },
                            style = MaterialTheme.typography.titleLarge,
                        )
                    },
                    colors =
                        TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.background,
                            scrolledContainerColor = MaterialTheme.colorScheme.background,
                        ),
                    actions = {
                        if (route.startsWith("detail:")) {
                            val inventory = data
                            inventory
                                ?.products
                                ?.find { it.id == route.substringAfter(":") }
                                ?.let { product ->
                                    ProductDetailMenu(
                                        product,
                                        inventory,
                                        onEdit = { route = "editProduct:${product.id}" },
                                        onDelete = {
                                            model.change("已删除", { route = "main" }) {
                                                Rules.deleteProduct(it, product.id)
                                            }
                                        },
                                    )
                                }
                        }
                    },
                    navigationIcon = {
                        IconButton(onClick = { back() }) {
                            Icon(Icons.AutoMirrored.Outlined.ArrowBack, "返回")
                        }
                    },
                )
        },
        bottomBar = {
            if (!isForm)
                Column {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.background,
                        tonalElevation = 0.dp,
                    ) {
                        listOf(
                                "物品" to ImageVector.vectorResource(R.drawable.ic_nav_inventory),
                                "统计" to Icons.Outlined.BarChart,
                                "管理" to Icons.Outlined.Tune,
                            )
                            .forEach { (name, icon) ->
                                NavigationBarItem(
                                    selected = tab == name,
                                    onClick = {
                                        tab = name
                                        route = "main"
                                    },
                                    icon = { Icon(icon, null, Modifier.size(24.dp)) },
                                    label = {
                                        Text(
                                            name,
                                            fontWeight =
                                                if (tab == name) FontWeight.SemiBold
                                                else FontWeight.Normal,
                                        )
                                    },
                                    colors =
                                        NavigationBarItemDefaults.colors(
                                            indicatorColor =
                                                MaterialTheme.colorScheme.primaryContainer,
                                            selectedIconColor =
                                                MaterialTheme.colorScheme.onPrimaryContainer,
                                            selectedTextColor = MaterialTheme.colorScheme.onSurface,
                                            unselectedIconColor =
                                                MaterialTheme.colorScheme.onSurfaceVariant,
                                            unselectedTextColor =
                                                MaterialTheme.colorScheme.onSurfaceVariant,
                                        ),
                                )
                            }
                    }
                }
        },
        snackbarHost = {},
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            Column(Modifier.fillMaxSize()) {
                val pendingFilter = model.pendingFilter
                val inventory =
                    remember(data, pendingFilter) {
                        data?.let {
                            if (pendingFilter == null || pendingFilter == it.preferences.filter) it
                            else it.copy(preferences = it.preferences.copy(filter = pendingFilter))
                        }
                    }
                if (inventory == null) {
                    if (error == null)
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator()
                        }
                    else
                        Column {
                            EmptyState(
                                "无法读取本地记录",
                                "重试",
                                "${error}\n可以重试，或从下方恢复完整备份。",
                                Icons.Outlined.ErrorOutline,
                                onAction = model::load,
                            )
                            ManageScreen(Inventory(), model) { route = it }
                        }
                } else
                    AnimatedContent(
                        route,
                        Modifier.fillMaxSize(),
                        transitionSpec = {
                            val forward = depth(targetState) >= depth(initialState)
                            val shift = if (forward) 1 else -1
                            (slideInHorizontally(tween(260)) { shift * it / 8 } +
                                    fadeIn(tween(220, delayMillis = 40)))
                                .togetherWith(
                                    slideOutHorizontally(tween(260)) { -shift * it / 12 } +
                                        fadeOut(tween(140))
                                )
                        },
                        label = "route",
                    ) { r ->
                        when {
                            r == "filters" ->
                                FilterScreen(inventory, inventory.preferences.filter) {
                                    model.filter(it)
                                    back()
                                }
                            r.startsWith("detail:") ->
                                inventory.products
                                    .find { it.id == r.substringAfter(":") }
                                    ?.let { p ->
                                        detailState.SaveableStateProvider(p.id) {
                                            DetailScreen(
                                                inventory,
                                                p,
                                                model,
                                                { route = it },
                                                {
                                                    returnRoute = route
                                                    route = "add:${p.id}"
                                                },
                                            )
                                        }
                                    }
                                    // A deleted product fades out without flashing the fallback.
                                    ?: run {
                                        if (transition.targetState != EnterExitState.PostExit)
                                            EmptyState("此商品已不存在", "返回物品") { route = "main" }
                                    }
                            r.startsWith("add:") ->
                                AcquisitionScreen(
                                    inventory,
                                    inventory.products.find { it.id == r.substringAfter(":") },
                                    model,
                                ) {
                                    back()
                                }
                            r.startsWith("editProduct:") ->
                                inventory.products
                                    .find { it.id == r.substringAfter(":") }
                                    ?.let { ProductEditScreen(inventory, it, model) { back() } }
                            r.startsWith("editBatch:") ->
                                inventory.batches
                                    .find { it.id == r.substringAfter(":") }
                                    ?.let { BatchEditScreen(inventory, it, model) { back() } }
                            r.startsWith("editPiece:") ->
                                inventory.pieces
                                    .find { it.id == r.substringAfter(":") }
                                    ?.let { PieceEditScreen(inventory, it, model) { back() } }
                            r.startsWith("action:") -> {
                                val parts = r.split(":")
                                inventory.batches
                                    .find { it.id == parts[1] }
                                    ?.let {
                                        ActionScreen(inventory, it, parts[2], model) { back() }
                                    }
                            }
                            r.startsWith("catalog:") ->
                                CatalogScreen(
                                    inventory,
                                    Catalog.valueOf(r.substringAfter(":")),
                                    model,
                                )
                            else ->
                                Crossfade(tab, label = "tab") { t ->
                                    mainState.SaveableStateProvider(t) {
                                        when (t) {
                                            "物品" ->
                                                HomeScreen(
                                                    inventory,
                                                    model.repository.photoDirectory,
                                                    { route = "detail:$it" },
                                                    {
                                                        returnRoute = route
                                                        route = "filters"
                                                    },
                                                    model,
                                                    add = {
                                                        returnRoute = "main"
                                                        route = "add:"
                                                    },
                                                )
                                            "统计" ->
                                                StatsScreen(
                                                    inventory,
                                                    model,
                                                    {
                                                        returnRoute = route
                                                        route = "filters"
                                                    },
                                                )
                                            else -> ManageScreen(inventory, model) { route = it }
                                        }
                                    }
                                }
                        }
                    }
            }
            if (busy)
                LinearProgressIndicator(
                    Modifier.align(Alignment.TopCenter).fillMaxWidth().testTag("operation-progress")
                )
            SnackbarHost(
                snackbar,
                Modifier.align(Alignment.TopCenter).padding(horizontal = 12.dp, vertical = 4.dp),
            ) { message ->
                Snackbar(
                    message,
                    shape = MaterialTheme.shapes.medium,
                    containerColor = MaterialTheme.colorScheme.inverseSurface,
                    contentColor = MaterialTheme.colorScheme.inverseOnSurface,
                    dismissActionContentColor = MaterialTheme.colorScheme.inverseOnSurface,
                )
            }
        }
    }
}

/** Navigation depth decides whether a screen slides in from the end or the start. */
private fun depth(route: String) =
    when {
        route == "main" -> 0
        route.startsWith("detail:") || route == "filters" || route.startsWith("catalog:") -> 1
        else -> 2
    }
