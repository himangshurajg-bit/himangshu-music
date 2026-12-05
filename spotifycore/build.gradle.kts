plugins {
  alias(libs.plugins.kotlin.serialization)
  kotlin("jvm")
}

kotlin {
  jvmToolchain(21)
  sourceSets {
    main {
      kotlin.srcDir("src")
    }
    test {
      kotlin.srcDir("tests")
    }
  }
}

dependencies {
  implementation(libs.ktor.client.core)
  implementation(libs.ktor.client.okhttp)
  implementation(libs.ktor.client.content.negotiation)
  implementation(libs.ktor.serialization.json)
  implementation(libs.ktor.client.encoding)
  implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.10.2")
  testImplementation(libs.junit)
}
