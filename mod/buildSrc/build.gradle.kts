plugins { java }

repositories { mavenCentral() }

dependencies {
    implementation(gradleApi())
    implementation("org.tomlj:tomlj:1.1.1")
    implementation("org.ow2.asm:asm-tree:9.10.1")
}
