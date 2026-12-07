package com.mygoods.core

enum class Catalog(val label: String) {
    CATEGORY("类别"),
    BRAND("品牌"),
    SOURCE("来源"),
    TAG("标签"),
}

fun Inventory.catalogValues(type: Catalog): List<String> =
    when (type) {
        Catalog.CATEGORY -> categories.map { it.name }
        Catalog.BRAND -> brands.toList()
        Catalog.SOURCE -> sources.toList()
        Catalog.TAG -> tags.toList()
    }.sorted()

fun Inventory.saveCatalog(
    type: Catalog,
    old: String?,
    rawName: String,
    category: Category? = null,
): Inventory {
    val name = rawName.trim()
    require(name.isNotEmpty()) { "名称不能为空" }
    if (old == "未分类" && type == Catalog.CATEGORY) require(name == old) { "默认类别不能改名" }
    val filter = preferences.filter
    val merged =
        when (type) {
            Catalog.CATEGORY ->
                copy(
                    categories =
                        categories.filterNot { it.name == old || it.name == name } +
                            (category
                                    ?: categories.find { it.name == name }
                                    ?: categories.find { it.name == old }
                                    ?: Category(name))
                                .copy(name = name),
                    products =
                        products.map { if (it.category == old) it.copy(category = name) else it },
                    preferences =
                        preferences.copy(
                            filter =
                                filter.copy(
                                    category = if (filter.category == old) name else filter.category
                                )
                        ),
                )
            Catalog.BRAND ->
                copy(
                    brands = brands - setOfNotNull(old) + name,
                    products = products.map { if (it.brand == old) it.copy(brand = name) else it },
                    preferences =
                        preferences.copy(
                            filter =
                                filter.copy(brand = if (filter.brand == old) name else filter.brand)
                        ),
                )
            Catalog.SOURCE ->
                copy(
                    sources = sources - setOfNotNull(old) + name,
                    batches = batches.map { if (it.source == old) it.copy(source = name) else it },
                )
            Catalog.TAG ->
                copy(
                    tags = tags - setOfNotNull(old) + name,
                    pieces =
                        pieces.map {
                            if (old in it.tags) it.copy(tags = it.tags - setOfNotNull(old) + name)
                            else it
                        },
                    preferences =
                        preferences.copy(
                            filter =
                                filter.copy(
                                    tags =
                                        if (old in filter.tags)
                                            filter.tags - setOfNotNull(old) + name
                                        else filter.tags
                                )
                        ),
                )
        }
    return merged.also(Rules::validate)
}

fun Inventory.removeCatalog(type: Catalog, name: String): Inventory =
    when (type) {
        Catalog.TAG ->
            copy(
                tags = tags - name,
                pieces = pieces.map { it.copy(tags = it.tags - name) },
                preferences =
                    preferences.copy(
                        filter = preferences.filter.copy(tags = preferences.filter.tags - name)
                    ),
            )
        else -> {
            val inUse =
                when (type) {
                    Catalog.CATEGORY -> name == "未分类" || products.any { it.category == name }
                    Catalog.BRAND -> products.any { it.brand == name }
                    Catalog.SOURCE -> batches.any { it.source == name }
                    else -> false
                }
            require(!inUse) { "此资料仍在使用，请先改名合并" }
            when (type) {
                Catalog.CATEGORY -> copy(categories = categories.filterNot { it.name == name })
                Catalog.BRAND -> copy(brands = brands - name)
                Catalog.SOURCE -> copy(sources = sources - name)
                else -> this
            }
        }
    }.also(Rules::validate)
