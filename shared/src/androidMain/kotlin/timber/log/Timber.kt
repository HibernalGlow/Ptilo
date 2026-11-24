package timber.log

import android.util.Log

/**
 * 上游 Shaft 源码专用日志桥接桩，将日志映射至 Android Log。
 */
object Timber {

    @JvmStatic
    fun tag(tag: String): Tree = Tree(tag)

    @JvmStatic
    fun d(message: String, vararg args: Any?) {
        defaultTree.d(message, *args)
    }

    @JvmStatic
    fun i(message: String, vararg args: Any?) {
        defaultTree.i(message, *args)
    }

    @JvmStatic
    fun w(message: String, vararg args: Any?) {
        defaultTree.w(message, *args)
    }

    @JvmStatic
    fun w(t: Throwable, message: String, vararg args: Any?) {
        defaultTree.w(t, message, *args)
    }

    @JvmStatic
    fun e(message: String, vararg args: Any?) {
        defaultTree.e(message, *args)
    }

    @JvmStatic
    fun e(t: Throwable, message: String, vararg args: Any?) {
        defaultTree.e(t, message, *args)
    }

    class Tree(private val tag: String = "PtiloShaft") {
        fun d(message: String, vararg args: Any?) {
            Log.d(tag, if (args.isEmpty()) message else String.format(message, *args))
        }

        fun i(message: String, vararg args: Any?) {
            Log.i(tag, if (args.isEmpty()) message else String.format(message, *args))
        }

        fun w(message: String, vararg args: Any?) {
            Log.w(tag, if (args.isEmpty()) message else String.format(message, *args))
        }

        fun w(t: Throwable, message: String, vararg args: Any?) {
            Log.w(tag, if (args.isEmpty()) message else String.format(message, *args), t)
        }

        fun e(message: String, vararg args: Any?) {
            Log.e(tag, if (args.isEmpty()) message else String.format(message, *args))
        }

        fun e(t: Throwable, message: String, vararg args: Any?) {
            Log.e(tag, if (args.isEmpty()) message else String.format(message, *args), t)
        }
    }

    private val defaultTree = Tree()
}
