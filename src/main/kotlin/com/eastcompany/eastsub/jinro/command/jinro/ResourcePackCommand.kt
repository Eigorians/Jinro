package com.eastcompany.eastsub.jinro.command.jinro

import com.eastcompany.eastsub.jinro.Jinro
import com.mojang.brigadier.arguments.StringArgumentType
import com.mojang.brigadier.builder.LiteralArgumentBuilder
import io.papermc.paper.command.brigadier.CommandSourceStack
import io.papermc.paper.command.brigadier.Commands
import io.papermc.paper.command.brigadier.argument.ArgumentTypes
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import org.bukkit.Bukkit
import org.bukkit.entity.Player
import java.net.URL
import java.security.MessageDigest
import java.util.*

class ResourcePackCommand : SubCommand {

    override val name: String = "resourcepack"
    private val plugin: Jinro get() = Jinro.instance

    override fun register(): LiteralArgumentBuilder<CommandSourceStack> {
        return Commands.literal(name)
            // 1. 引数なし: 自分自身にリソースパックを送信
            .executes { context ->
                val sender = context.source.sender
                if (sender is Player) {
                    sendPackToPlayer(sender)
                } else {
                    sender.sendMessage(Component.text("このコマンドはプレイヤーのみ実行できます。", NamedTextColor.RED))
                }
                1
            }
            // 2. set <url> コマンド: URLを整形・保存して非同期ハッシュ計算
            // 2. set <url> コマンド
            .then(
                Commands.literal("set")
                    .then(
                        // ★ ここを string() から greedyString() に変更
                        Commands.argument("url", StringArgumentType.greedyString())
                            .executes { context ->
                                val rawUrl = StringArgumentType.getString(context, "url")
                                val sender = context.source.sender

                                // URLの自動変換ロジック
                                val processedUrl = processUrl(rawUrl)

                                // Configに保存
                                plugin.config.set("resource-pack.url", processedUrl)
                                plugin.saveConfig()

                                sender.sendMessage(Component.text("URLを登録し、ハッシュ計算を開始しました。", NamedTextColor.GREEN))
                                sender.sendMessage(Component.text("修正後URL: $processedUrl", NamedTextColor.GRAY))

                                // 非同期でハッシュを計算して保存
                                calculateAndSaveHash(processedUrl)
                                1
                            }
                    )
            )
            // 3. send <player> コマンド: 特定のプレイヤー(またはセレクター)に送信
            .then(
                Commands.literal("send")
                    .then(
                        Commands.argument("player", ArgumentTypes.player())
                            .executes { context ->
                                val sender = context.source.sender
                                val url = plugin.config.getString("resource-pack.url")
                                val hashStr = plugin.config.getString("resource-pack.hash")

                                if (url == null || hashStr == null) {
                                    sender.sendMessage(Component.text("リソースパック情報、またはハッシュが未生成です。URLを確認してください。", NamedTextColor.RED))
                                    return@executes 0
                                }

                                // BrigadierのPlayerセレクターから対象プレイヤーのリストを取得
                                val selector = context.getArgument("player", io.papermc.paper.command.brigadier.argument.resolvers.selector.PlayerSelectorArgumentResolver::class.java)
                                val targets = selector.resolve(context.source)

                                if (targets.isEmpty()) {
                                    sender.sendMessage(Component.text("プレイヤーが見つかりません。", NamedTextColor.RED))
                                    return@executes 0
                                }

                                val hashBytes = HexFormat.of().parseHex(hashStr)
                                for (targetPlayer in targets) {
                                    targetPlayer.setResourcePack(url, hashBytes)
                                }

                                sender.sendMessage(Component.text("${targets.size}人のプレイヤーにリソースパックを送信しました。", NamedTextColor.GREEN))
                                1
                            }
                    )
            )
    }

    /**
     * 指定したプレイヤーに現在Configに保存されているリソースパックを送信する
     */
    private fun sendPackToPlayer(player: Player) {
        val url = plugin.config.getString("resource-pack.url")
        val hashStr = plugin.config.getString("resource-pack.hash")

        if (url == null || hashStr == null) {
            player.sendMessage(Component.text("リソースパック情報、またはハッシュが未生成です。/jinro resourcepack set で登録してください。", NamedTextColor.RED))
            return
        }

        val hashBytes = HexFormat.of().parseHex(hashStr)
        player.setResourcePack(url, hashBytes)
    }

    /**
     * 入力されたURLを各種ストレージサービスに合わせてダイレクトダウンロードURLに変換する
     */
    private fun processUrl(rawUrl: String): String {
        var processedUrl = rawUrl

        // GitHub の変換
        if (processedUrl.contains("github.com") && processedUrl.contains("/blob/")) {
            processedUrl = processedUrl.replace("github.com", "raw.githubusercontent.com")
                .replace("/blob/", "/")
        }
        // Gigafile の変換
        else if (processedUrl.contains("gigafile.nu")) {
            val lastSlashIndex = processedUrl.lastIndexOf("/")
            if (lastSlashIndex != -1) {
                val domain = processedUrl.substring(0, lastSlashIndex)
                val fileKey = processedUrl.substring(lastSlashIndex + 1)
                processedUrl = "$domain/download.php?file=$fileKey"
            }
        }
        // Google Drive の変換
        else if (processedUrl.contains("drive.google.com")) {
            try {
                var fileId = ""
                if (processedUrl.contains("/d/")) {
                    val start = processedUrl.indexOf("/d/") + 3
                    var end = processedUrl.indexOf("/", start)
                    if (end == -1) end = processedUrl.length
                    fileId = processedUrl.substring(start, end)
                } else if (processedUrl.contains("id=")) {
                    val start = processedUrl.indexOf("id=") + 3
                    var end = processedUrl.indexOf("&", start)
                    if (end == -1) end = processedUrl.length
                    fileId = processedUrl.substring(start, end)
                }

                if (fileId.isNotEmpty()) {
                    processedUrl = "https://docs.google.com/uc?export=download&id=$fileId"
                }
            } catch (e: Exception) {
                plugin.logger.warning("Google Drive URL の解析に失敗しました。")
            }
        }
        return processedUrl
    }

    /**
     * URLからファイルをダウンロードし、非同期でSHA-1ハッシュを計算・Configへ保存する
     */
    private fun calculateAndSaveHash(urlStr: String) {
        if (urlStr.isEmpty()) return

        // BukkitのSchedulerを使用して非同期処理を実行
        Bukkit.getScheduler().runTaskAsynchronously(plugin, Runnable {
            try {
                val downloadUrl = URL(urlStr)
                val digest = MessageDigest.getInstance("SHA-1")

                downloadUrl.openStream().use { inputStream ->
                    val buffer = ByteArray(1024)
                    var bytesRead: Int
                    while (inputStream.read(buffer).also { bytesRead = it } != -1) {
                        digest.update(buffer, 0, bytesRead)
                    }
                }

                val hashBytes = digest.digest()
                val hexHashStr = HexFormat.of().formatHex(hashBytes)

                // メインスレッドでConfigへ保存
                Bukkit.getScheduler().runTask(plugin, Runnable {
                    plugin.config.set("resource-pack.hash", hexHashStr)
                    plugin.saveConfig()
                    plugin.logger.info("ResourcePack Hash calculated: $hexHashStr")
                })

            } catch (e: Exception) {
                plugin.logger.severe("Hash calculation failed: ${e.message}")
            }
        })
    }
}