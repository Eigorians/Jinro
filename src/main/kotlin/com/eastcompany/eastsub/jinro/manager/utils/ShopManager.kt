package com.eastcompany.eastsub.jinro.manager.utils

import com.eastcompany.eastsub.jinro.Jinro
import com.eastcompany.eastsub.jinro.item.shop.ItemRegistry
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import org.bukkit.Material
import org.bukkit.NamespacedKey
import org.bukkit.entity.EntityType
import org.bukkit.entity.WanderingTrader
import org.bukkit.inventory.ItemStack
import org.bukkit.inventory.MerchantRecipe
import org.bukkit.persistence.PersistentDataType

/**
 * ショップの行商人。試合中だけでなく、試合の前後もロビーなどに常に立たせておく（試合外でも買える）。
 */
object ShopManager : org.bukkit.event.Listener {

    private val plugin: Jinro get() = Jinro.Companion.instance
    private val SHOP_KEY = NamespacedKey(plugin, "is_shop")
    /** 行商人がどの種類のショップか（ShopCategory.id） */
    private val CATEGORY_KEY = NamespacedKey(plugin, "shop_category")
    private val activeVillagers = mutableListOf<WanderingTrader>()

    fun setupShops() {
        clearActiveShops()
        spawnShops()
    }

    /** 試合中でなければ、今の設定（マップ・値段・設置場所）でショップを出し直す */
    fun refreshIfIdle() {
        if (!com.eastcompany.eastsub.jinro.manager.JinroGameManager.isGameRunning) setupShops()
    }

    /** このプラグインのショップか */
    fun isShop(entity: org.bukkit.entity.Entity): Boolean =
        entity.persistentDataContainer.has(SHOP_KEY, PersistentDataType.BYTE)


    fun spawnShops() {
        val config = plugin.configManager.gameConfig
        val mapData = config.mapData[config.selectedMap] ?: return

        // 値段のキー（"bread_1", "iron_sword" など）→ 商品と値段
        fun itemsFor(keys: Collection<String>): List<Pair<ItemStack, Int>> = keys.mapNotNull { itemKey ->
            val price = config.shopPrices[itemKey] ?: config.defaultShopPrices[itemKey] ?: return@mapNotNull null
            val customItem = ItemRegistry.get(REGISTRY_ALIAS[itemKey] ?: itemKey) ?: return@mapNotNull null
            // "bread_5" のようなキーなら数量を5、それ以外は1
            val amount = if (itemKey.endsWith("_5")) 5 else 1
            customItem.create(amount) to price
        }

        // 種類ごとのショップ
        com.eastcompany.eastsub.jinro.item.shop.ShopCategory.entries.forEach { category ->
            val items = itemsFor(category.itemKeys)
            com.eastcompany.eastsub.jinro.item.shop.ShopCategory.locationsOf(mapData, category).forEach {
                spawnTrader(it, category.label, category.color, items)?.persistentDataContainer
                    ?.set(CATEGORY_KEY, PersistentDataType.STRING, category.id)
            }
        }
    }

    /** ショップの値段のキーと、アイテムの登録名が違うもの */
    private val REGISTRY_ALIAS = mapOf("smoke" to "smoke_bomb")

    private fun spawnTrader(loc: org.bukkit.Location, name: String, color: NamedTextColor, items: List<Pair<ItemStack, Int>>): WanderingTrader? {
        val trader = loc.world?.spawnEntity(loc, EntityType.WANDERING_TRADER) as? WanderingTrader ?: return null

        trader.persistentDataContainer.set(SHOP_KEY, PersistentDataType.BYTE, 1.toByte())
        trader.setAI(false)
        trader.isInvulnerable = true
        trader.customName(Component.text(name, color))
        trader.isCustomNameVisible = true

        // ItemStackベースのレシピを設定
        trader.recipes = createRecipes(items)

        trader.isSilent = true
        trader.despawnDelay = 0      // 行商人が時間で消えないようにする
        trader.isPersistent = false  // ワールドに保存しない（起動時に出し直す）
        trader.setRemoveWhenFarAway(false)
        activeVillagers.add(trader)
        return trader
    }

    // ─── 試合中に商品を変える（クエストなど）。試合が終わってショップを出し直すと元に戻る ───

    /** その種類のショップの行商人 */
    fun tradersOf(category: com.eastcompany.eastsub.jinro.item.shop.ShopCategory): List<WanderingTrader> =
        activeVillagers.filter { it.isValid && it.persistentDataContainer.get(CATEGORY_KEY, PersistentDataType.STRING) == category.id }

    /** 商品を1つ追加する（maxUses 回まで買える。行商人ごとに数える） */
    fun addOffer(category: com.eastcompany.eastsub.jinro.item.shop.ShopCategory, item: ItemStack, price: Int, maxUses: Int) {
        tradersOf(category).forEach { trader ->
            val recipe = MerchantRecipe(item.clone(), maxUses)
            recipe.addIngredient(ItemStack(Material.EMERALD, price))
            trader.recipes = trader.recipes + recipe
        }
    }

    /** 商品を置き換える。transform が null を返した商品はそのまま */
    fun replaceOffers(category: com.eastcompany.eastsub.jinro.item.shop.ShopCategory, transform: (ItemStack) -> ItemStack?) {
        tradersOf(category).forEach { trader ->
            trader.recipes = trader.recipes.map { old ->
                val newResult = transform(old.result) ?: return@map old
                MerchantRecipe(newResult, old.uses, old.maxUses, old.hasExperienceReward(), old.villagerExperience, old.priceMultiplier)
                    .apply { ingredients = old.ingredients }
            }
        }
    }

    /**
     * 各CustomItemから作られたItemStackと、エメラルド価格を元に取引を設定
     */
    private fun createRecipes(items: List<Pair<ItemStack, Int>>): List<MerchantRecipe> {
        val recipes = mutableListOf<MerchantRecipe>()

        items.forEach { (resultItem, price) ->
            val recipe = MerchantRecipe(resultItem, 99999)

            // 基本コストとしてエメラルドを要求
            recipe.addIngredient(ItemStack(Material.EMERALD, price))

            // 💡 特殊ルール: 購入するものが「鉄の剣」なら、追加で「木の剣」を要求する
            if (resultItem.type == Material.IRON_SWORD) {
                // 要求する木の剣も、バニラではなくCustomItem(WoodSwordItem)から正しく生成したものにする
                ItemRegistry.get("wood_sword")?.let { woodSwordItem ->
                    recipe.addIngredient(woodSwordItem.create(1))
                } ?: run {
                    // 万が一レジストリにない場合のフォールバック
                    recipe.addIngredient(ItemStack(Material.WOODEN_SWORD, 1))
                }
            }

            recipes.add(recipe)
        }
        return recipes
    }

    fun clearActiveShops() {
        activeVillagers.forEach { it.remove() }
        activeVillagers.clear()
        // 前回の起動で残ったものなども、印の付いた行商人はすべて消す
        org.bukkit.Bukkit.getWorlds().forEach { world ->
            world.getEntitiesByClass(WanderingTrader::class.java).filter { isShop(it) }.forEach { it.remove() }
        }
    }
}