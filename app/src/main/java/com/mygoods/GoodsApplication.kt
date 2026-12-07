package com.mygoods

import android.app.Application
import com.mygoods.data.InventoryRepository

class GoodsApplication : Application() {
    val repository by lazy { InventoryRepository(filesDir) }
}
