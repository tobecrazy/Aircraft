package com.young.gomoku.gui

import android.app.Activity
import android.app.Application
import android.content.Intent
import android.os.Bundle
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsOwner
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.test.platform.app.InstrumentationRegistry

/**
 * Shared helpers for the connected Gomoku screen tests.
 *
 * Deliberately no ActivityScenario and no ComposeTestRule: both idle the main
 * thread before returning, and a continuously ticking game screen can keep it
 * busy long enough for that to block instead of time out. These helpers start
 * the activity directly, track its lifecycle, and poll the live semantics tree.
 */

private object ScreenTracker : Application.ActivityLifecycleCallbacks {
    private val resumed = java.util.concurrent.ConcurrentHashMap<Class<out Activity>, Activity>()
    private var installed = false

    fun install() {
        if (installed) return
        val application = InstrumentationRegistry.getInstrumentation()
            .targetContext.applicationContext as Application
        application.registerActivityLifecycleCallbacks(this)
        installed = true
    }

    fun find(clazz: Class<out Activity>): Activity? = resumed[clazz]

    fun forget(clazz: Class<out Activity>) {
        resumed.remove(clazz)
    }

    override fun onActivityResumed(activity: Activity) {
        resumed[activity.javaClass] = activity
    }

    override fun onActivityDestroyed(activity: Activity) {
        resumed.remove(activity.javaClass, activity)
    }

    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {}
    override fun onActivityStarted(activity: Activity) {}
    override fun onActivityPaused(activity: Activity) {}
    override fun onActivityStopped(activity: Activity) {}
    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) {}
}

internal fun scenarioString(res: Int, vararg formatArgs: Any): String =
    InstrumentationRegistry.getInstrumentation().targetContext.getString(res, *formatArgs)

/** Opens [clazz] in its own task and waits for it to resume; no idling involved. */
internal fun <A : Activity> openScreen(clazz: Class<A>, timeoutMs: Long = 60_000): A {
    ScreenTracker.install()
    ScreenTracker.forget(clazz)
    val context = InstrumentationRegistry.getInstrumentation().targetContext
    context.startActivity(Intent(context, clazz).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    val deadline = SystemClock.elapsedRealtime() + timeoutMs
    while (SystemClock.elapsedRealtime() < deadline) {
        val activity = ScreenTracker.find(clazz)
        if (activity != null) return activity as A
        Thread.sleep(100)
    }
    error("${clazz.simpleName} did not resume within ${timeoutMs}ms")
}

/** Runs [block] with an open screen and always finishes it afterwards. */
internal inline fun <A : Activity> withScreen(clazz: Class<A>, block: (A) -> Unit) {
    val screen = openScreen(clazz)
    try {
        block(screen)
    } finally {
        screen.closeScreen()
    }
}

internal fun Activity.closeScreen(timeoutMs: Long = 15_000) {
    val instrumentation = InstrumentationRegistry.getInstrumentation()
    runCatching { instrumentation.runOnMainSync { if (!isFinishing) finish() } }
    val deadline = SystemClock.elapsedRealtime() + timeoutMs
    while (SystemClock.elapsedRealtime() < deadline) {
        if (ScreenTracker.find(javaClass) !== this) return
        Thread.sleep(100)
    }
}

/** Polls until [text] is present in this window; false after [timeoutMs]. */
internal fun Activity.waitForText(text: String, timeoutMs: Long = 30_000): Boolean {
    val deadline = SystemClock.elapsedRealtime() + timeoutMs
    while (SystemClock.elapsedRealtime() < deadline) {
        if (hasTextNow(text)) return true
        Thread.sleep(200)
    }
    return false
}

internal fun Activity.waitForText(res: Int, timeoutMs: Long = 30_000): Boolean =
    waitForText(scenarioString(res), timeoutMs)

/** Polls until [text] is gone from this window; false if it is still there. */
internal fun Activity.waitForNoText(res: Int, timeoutMs: Long = 10_000): Boolean {
    val text = scenarioString(res)
    val deadline = SystemClock.elapsedRealtime() + timeoutMs
    while (SystemClock.elapsedRealtime() < deadline) {
        if (!hasTextNow(text)) return true
        Thread.sleep(200)
    }
    return false
}

/** Clicks the first node carrying [tag]; false when it never becomes clickable. */
internal fun Activity.clickTag(tag: String, timeoutMs: Long = 10_000): Boolean {
    val deadline = SystemClock.elapsedRealtime() + timeoutMs
    while (true) {
        var clicked = false
        runCatching {
            InstrumentationRegistry.getInstrumentation().runOnMainSync {
                val root = window.decorView.findSemanticsOwner()?.rootSemanticsNode
                    ?: return@runOnMainSync
                val target = findAllNodes(root).firstOrNull {
                    it.config.getOrNull(SemanticsProperties.TestTag) == tag
                } ?: return@runOnMainSync
                val click = target.config.getOrNull(SemanticsActions.OnClick)?.action
                    ?: return@runOnMainSync
                click()
                clicked = true
            }
        }
        if (clicked) return true
        if (SystemClock.elapsedRealtime() >= deadline) return false
        Thread.sleep(100)
    }
}

private fun Activity.hasTextNow(text: String): Boolean {
    var found = false
    runCatching {
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            val root = window.decorView.findSemanticsOwner()?.rootSemanticsNode
            found = root != null && findAllNodes(root).any { node ->
                node.displayText()?.contains(text) == true
            }
        }
    }
    return found
}

// AndroidComposeView is internal; reach its Owner.semanticsOwner reflectively.
private val composeRuntimeClass by lazy { Class.forName("androidx.compose.ui.platform.AndroidComposeView") }

private fun View.findSemanticsOwner(): SemanticsOwner? {
    if (composeRuntimeClass.isInstance(this)) {
        val getter = composeRuntimeClass.getMethod("getSemanticsOwner")
        getter.isAccessible = true
        return getter.invoke(this) as? SemanticsOwner
    }
    if (this is ViewGroup) {
        for (i in 0 until childCount) {
            getChildAt(i).findSemanticsOwner()?.let { return it }
        }
    }
    return null
}

private fun findAllNodes(node: SemanticsNode): List<SemanticsNode> =
    listOf(node) + node.children.flatMap(::findAllNodes)

private fun SemanticsNode.displayText(): String? {
    val parts = buildList {
        config.getOrNull(SemanticsProperties.EditableText)?.text?.let { if (it.isNotEmpty()) add(it) }
        config.getOrNull(SemanticsProperties.Text)?.let { texts ->
            if (texts.isNotEmpty()) add(texts.joinToString("") { it.toString() })
        }
        config.getOrNull(SemanticsProperties.ContentDescription)?.let { descriptions ->
            if (descriptions.isNotEmpty()) add(descriptions.joinToString(" "))
        }
    }
    return if (parts.isEmpty()) null else parts.joinToString(" ")
}
