plugins {
    kotlin("jvm") version "2.4.0-RC2"
    id("com.gradleup.shadow") version "8.3.0"
    id("xyz.jpenilla.run-paper") version "2.3.1"
}

group = "com.eastcompany.eastsub"
version = "1.0-SNAPSHOT"

repositories {
    mavenCentral()
    // 提示された新しい表記に統一（重複を削除）
    maven {
        url = uri("https://repo.papermc.io/repository/maven-public/")
    }
}

dependencies {
    // 提示された新しいバージョン表記
    compileOnly("io.papermc.paper:paper-api:26.3.build.+")
    implementation("org.jetbrains.kotlin:kotlin-stdlib-jdk8")
}

tasks {
    runServer {
        // バージョンアップに合わせて実行サーバーのバージョンも適宜変更してください
        // 例: Java 25 / Paper 新Ver が 1.21.4 ベースなら "1.21.4" に変更
        minecraftVersion("26.3")
    }
}

// Java 25への変更。Kotlinプラグインを使用しているため、
// kotlin.jvmToolchain に設定を集約するのが最も確実でスマートです。
val targetJavaVersion = 25
kotlin {
    jvmToolchain(targetJavaVersion)
}

// shadowJarの依存関係を推奨される記述（タスクグラフの構成）に整理
tasks.build {
    dependsOn(tasks.shadowJar)
}

tasks.processResources {
    val props = mapOf("version" to version)
    inputs.properties(props)
    filteringCharset = "UTF-8"
    filesMatching("paper-plugin.yml") {
        expand(props)
    }
}

// copyJarタスクの定義
// 稼働中のサーバーの jar を直接上書きすると NoClassDefFoundError になるため、
// plugins/update に置き、次回のサーバー起動時に Paper に差し替えてもらう（同じファイル名の jar が置き換わる）
tasks.register<Copy>("copyJar") {
    from(tasks.shadowJar.get().archiveFile)
    into("C:/Users/tanak/Minecraft/MC_Server/plugins/update")
}

// buildタスクが成功したら自動でcopyJarを実行
tasks.build {
    finalizedBy("copyJar")
}