plugins {
	kotlin("jvm") version "2.3.21"
	kotlin("plugin.spring") version "2.3.21"
	id("org.springframework.boot") version "4.1.2"
	id("io.spring.dependency-management") version "1.1.7"
	// id("com.google.protobuf") version "0.9.6"
	id("org.asciidoctor.jvm.convert") version "4.0.5"
	// kotlin("plugin.jpa") version "2.3.21"
}

group = "com.main"
version = "0.0.1-SNAPSHOT"

java {
	toolchain {
		languageVersion = JavaLanguageVersion.of(25)
	}
}

repositories {
	mavenCentral()
}

extra["snippetsDir"] = file("build/generated-snippets")
extra["springCloudGcpVersion"] = "8.2.2"
extra["springCloudVersion"] = "2025.1.4"

// configurations.all {
// 	exclude(group = "org.springframework.boot", module = "spring-boot-starter-logging")
// }

dependencies {
    // Use Log4j2 instead of Logback
    // implementation("org.springframework.boot:spring-boot-starter-log4j2")
    // Required for Log4j2 to parse log4j2.yml files
    // implementation("com.fasterxml.jackson.dataformat:jackson-dataformat-yaml")
	implementation("org.springframework.boot:spring-boot-starter-actuator")
	// implementation("org.springframework.boot:spring-boot-starter-data-jpa")
	// implementation("org.springframework.boot:spring-boot-starter-graphql")
	// implementation("org.springframework.boot:spring-boot-starter-grpc-server")
	implementation("org.springframework.boot:spring-boot-starter-security")
	// Argon2id password hashing (Argon2PasswordEncoder). Version comes from the Spring Cloud BOM (bc-jdk18on-bom).
	implementation("org.bouncycastle:bcprov-jdk18on")
	// Bearer-token (JWT) resource server. Access tokens are ML-DSA-signed by our own encoder/decoder (jwt package).
	implementation("org.springframework.boot:spring-boot-starter-oauth2-resource-server")
	implementation("org.springframework.boot:spring-boot-starter-webflux")
	// implementation("org.springframework.boot:spring-boot-starter-websocket")
	// implementation("com.google.cloud:spring-cloud-gcp-starter-pubsub")
	// implementation("com.google.cloud:spring-cloud-gcp-starter-storage")
	implementation("io.projectreactor.kotlin:reactor-kotlin-extensions")
	implementation("org.jetbrains.kotlin:kotlin-reflect")
	implementation("org.jetbrains.kotlinx:kotlinx-coroutines-reactor")
	implementation("tools.jackson.module:jackson-module-kotlin")
    implementation("net.datafaker:datafaker:2.4.2")
	implementation("org.springframework.boot:spring-boot-starter-data-r2dbc")
	runtimeOnly("org.postgresql:r2dbc-postgresql")
	developmentOnly("org.springframework.boot:spring-boot-devtools")
	testImplementation("org.springframework.boot:spring-boot-starter-actuator-test")
	// testImplementation("org.springframework.boot:spring-boot-starter-data-jpa-test")
	// testImplementation("org.springframework.boot:spring-boot-starter-graphql-test")
	// testImplementation("org.springframework.boot:spring-boot-starter-grpc-server-test")
	testImplementation("org.springframework.boot:spring-boot-starter-restdocs")
	testImplementation("org.springframework.boot:spring-boot-starter-security-test")
	// testImplementation("org.springframework.boot:spring-boot-starter-webmvc-test")
	// testImplementation("org.springframework.boot:spring-boot-starter-websocket-test")
	testImplementation("org.jetbrains.kotlin:kotlin-test-junit5")
	// testImplementation("org.springframework.restdocs:spring-restdocs-mockmvc")
	testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

dependencyManagement {
	imports {
		mavenBom("com.google.cloud:spring-cloud-gcp-dependencies:${property("springCloudGcpVersion")}")
		mavenBom("org.springframework.cloud:spring-cloud-dependencies:${property("springCloudVersion")}")
	}
}

kotlin {
	compilerOptions {
		freeCompilerArgs.addAll("-Xjsr305=strict", "-Xannotation-default-target=param-property")
	}
}

// allOpen {
// 	annotation("jakarta.persistence.Entity")
// 	annotation("jakarta.persistence.MappedSuperclass")
// 	annotation("jakarta.persistence.Embeddable")
// }

tasks.withType<Test> {
	useJUnitPlatform()
}

tasks.test {
	outputs.dir(project.extra["snippetsDir"]!!)
}

tasks.asciidoctor {
	inputs.dir(project.extra["snippetsDir"]!!)
	dependsOn(tasks.test)
}
