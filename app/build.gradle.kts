import com.android.build.api.instrumentation.AsmClassVisitorFactory
import com.android.build.api.instrumentation.ClassContext
import com.android.build.api.instrumentation.ClassData
import com.android.build.api.instrumentation.FramesComputationMode
import com.android.build.api.instrumentation.InstrumentationParameters
import com.android.build.api.instrumentation.InstrumentationScope
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.tasks.KotlinCompile
import org.jetbrains.kotlin.konan.properties.Properties
import org.objectweb.asm.AnnotationVisitor
import org.objectweb.asm.ClassVisitor
import org.objectweb.asm.MethodVisitor
import org.objectweb.asm.Opcodes
import java.io.FileInputStream

plugins {
    alias(libs.plugins.android)
    alias(libs.plugins.ksp)
    alias(libs.plugins.detekt)
}

val keystorePropertiesFile: File = rootProject.file("keystore.properties")
val keystoreProperties = Properties()
if (keystorePropertiesFile.exists()) {
    keystoreProperties.load(FileInputStream(keystorePropertiesFile))
}

fun hasSigningVars(): Boolean {
    return providers.environmentVariable("SIGNING_KEY_ALIAS").orNull != null
            && providers.environmentVariable("SIGNING_KEY_PASSWORD").orNull != null
            && providers.environmentVariable("SIGNING_STORE_FILE").orNull != null
            && providers.environmentVariable("SIGNING_STORE_PASSWORD").orNull != null
}

android {
    compileSdk = project.libs.versions.app.build.compileSDKVersion.get().toInt()

    defaultConfig {
        applicationId = project.property("APP_ID").toString()
        minSdk = project.libs.versions.app.build.minimumSDK.get().toInt()
        targetSdk = project.libs.versions.app.build.targetSDK.get().toInt()
        versionName = project.property("VERSION_NAME").toString()
        versionCode = project.property("VERSION_CODE").toString().toInt()
        applicationId = "com.frankfrankultimate.cosmoslauncher"
        ksp {
            arg("room.schemaLocation", "$projectDir/schemas")
        }
    }

    signingConfigs {
        create("debugConfig") {
            storeFile = file("${rootDir}/debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
        if (keystorePropertiesFile.exists()) {
            register("release") {
                keyAlias = keystoreProperties.getProperty("keyAlias")
                keyPassword = keystoreProperties.getProperty("keyPassword")
                storeFile = file(keystoreProperties.getProperty("storeFile"))
                storePassword = keystoreProperties.getProperty("storePassword")
            }
        } else if (hasSigningVars()) {
            register("release") {
                keyAlias = providers.environmentVariable("SIGNING_KEY_ALIAS").get()
                keyPassword = providers.environmentVariable("SIGNING_KEY_PASSWORD").get()
                storeFile = file(providers.environmentVariable("SIGNING_STORE_FILE").get())
                storePassword = providers.environmentVariable("SIGNING_STORE_PASSWORD").get()
            }
        } else {
            logger.warn("Warning: No signing config found. Build will be unsigned.")
        }
    }

    buildFeatures {
        viewBinding = true
        buildConfig = true
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            signingConfig = signingConfigs.getByName("debugConfig")
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            if (keystorePropertiesFile.exists() || hasSigningVars()) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }

    sourceSets {
        getByName("main").java.directories.add("src/main/kotlin")
    }

    compileOptions {
        val currentJavaVersionFromLibs = JavaVersion.valueOf(libs.versions.app.build.javaVersion.get())
        sourceCompatibility = currentJavaVersionFromLibs
        targetCompatibility = currentJavaVersionFromLibs
    }

    dependenciesInfo {
        includeInApk = false
    }

    androidResources {
        @Suppress("UnstableApiUsage")
        generateLocaleConfig = true
    }

    tasks.withType<KotlinCompile> {
        compilerOptions.jvmTarget.set(
            JvmTarget.fromTarget(project.libs.versions.app.build.kotlinJVMTarget.get())
        )
    }

    namespace = project.property("APP_ID").toString()

    lint {
        checkReleaseBuilds = false
        abortOnError = true
        warningsAsErrors = false
        baseline = file("lint-baseline.xml")
        lintConfig = rootProject.file("lint.xml")
    }

    bundle {
        language {
            enableSplit = false
        }
    }
}

abstract class DisableFossifyPackageChecksVisitorFactory :
    AsmClassVisitorFactory<InstrumentationParameters.None> {

    override fun createClassVisitor(
        classContext: ClassContext,
        nextClassVisitor: ClassVisitor
    ): ClassVisitor {
        val className = classContext.currentClassData.className
        return object : ClassVisitor(instrumentationContext.apiVersion.get(), nextClassVisitor) {
            override fun visitMethod(
                access: Int,
                name: String?,
                descriptor: String?,
                signature: String?,
                exceptions: Array<out String>?
            ): MethodVisitor? {
                val mv = super.visitMethod(access, name, descriptor, signature, exceptions) ?: return null
                return when {
                    className == "org.fossify.commons.extensions.ActivityKt" &&
                        (name == "showModdedAppWarning" || name == "showSideloadingDialog") &&
                        descriptor?.endsWith(")V") == true -> {
                        object : MethodVisitor(api, null) {
                            override fun visitParameter(paramName: String?, access: Int) {
                                mv.visitParameter(paramName, access)
                            }

                            override fun visitAnnotation(desc: String?, visible: Boolean): AnnotationVisitor? {
                                return mv.visitAnnotation(desc, visible)
                            }

                            override fun visitCode() {
                                mv.visitCode()
                                mv.visitInsn(Opcodes.RETURN)
                                mv.visitMaxs(0, 1)
                                mv.visitEnd()
                            }
                        }
                    }

                    className == "org.fossify.commons.extensions.ActivityKt" &&
                        name == "checkAppSideloading" &&
                        descriptor == "(Landroid/app/Activity;)Z" -> {
                        object : MethodVisitor(api, null) {
                            override fun visitParameter(paramName: String?, access: Int) {
                                mv.visitParameter(paramName, access)
                            }

                            override fun visitAnnotation(desc: String?, visible: Boolean): AnnotationVisitor? {
                                return mv.visitAnnotation(desc, visible)
                            }

                            override fun visitCode() {
                                mv.visitCode()
                                mv.visitInsn(Opcodes.ICONST_0)
                                mv.visitInsn(Opcodes.IRETURN)
                                mv.visitMaxs(1, 1)
                                mv.visitEnd()
                            }
                        }
                    }

                    className == "org.fossify.commons.activities.BaseSimpleActivity" &&
                        name == "onCreate" &&
                        descriptor == "(Landroid/os/Bundle;)V" -> {
                        object : MethodVisitor(api, mv) {
                            override fun visitMethodInsn(
                                opcode: Int,
                                owner: String?,
                                methodName: String?,
                                methodDescriptor: String?,
                                isInterface: Boolean
                            ) {
                                if (opcode == Opcodes.INVOKESTATIC &&
                                    owner == "org/fossify/commons/extensions/ActivityKt" &&
                                    methodName == "showModdedAppWarning"
                                ) {
                                    // Pop the BaseSimpleActivity receiver pushed onto the stack before INVOKESTATIC
                                    super.visitInsn(Opcodes.POP)
                                } else {
                                    super.visitMethodInsn(opcode, owner, methodName, methodDescriptor, isInterface)
                                }
                            }
                        }
                    }

                    else -> mv
                }
            }
        }
    }

    override fun isInstrumentable(classData: ClassData): Boolean {
        return classData.className == "org.fossify.commons.extensions.ActivityKt" ||
            classData.className == "org.fossify.commons.activities.BaseSimpleActivity"
    }
}

androidComponents {
    onVariants { variant ->
        variant.instrumentation.transformClassesWith(
            DisableFossifyPackageChecksVisitorFactory::class.java,
            InstrumentationScope.ALL
        ) {}
        variant.instrumentation.setAsmFramesComputationMode(
            FramesComputationMode.COMPUTE_FRAMES_FOR_INSTRUMENTED_METHODS
        )
    }
}

detekt {
    baseline = file("detekt-baseline.xml")
    config.setFrom("$rootDir/detekt.yml")
    buildUponDefaultConfig = true
    allRules = false
}

dependencies {
    implementation(libs.fossify.commons)

    implementation(libs.bundles.room)
    ksp(libs.androidx.room.compiler)
    detektPlugins(libs.compose.detekt)
}
