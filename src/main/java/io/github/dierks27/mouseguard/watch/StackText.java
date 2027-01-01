package io.github.dierks27.mouseguard.watch;

import java.lang.management.ThreadInfo;

/** Turns a thread's state into a few short lines. */
final class StackText {
	private StackText() {
	}

	static String of(Thread.State state, String lock, String lockOwner, StackTraceElement[] frames, int maxFrames) {
		StringBuilder out = new StringBuilder("    thread is ").append(state);
		if (lock != null) {
			out.append(", waits for ").append(lock);
		}
		if (lockOwner != null) {
			out.append(" held by thread \"").append(lockOwner).append('"');
		}
		out.append('\n');
		int n = Math.min(frames.length, maxFrames);
		for (int i = 0; i < n; i++) {
			StackTraceElement f = frames[i];
			out.append("      at ").append(f.getClassName()).append('.').append(f.getMethodName())
					.append(f.isNativeMethod() ? "(native)" : ":" + f.getLineNumber()).append('\n');
		}
		if (frames.length > n) {
			out.append("      ... ").append(frames.length - n).append(" more\n");
		}
		return out.toString();
	}

	static String of(ThreadInfo info, int maxFrames) {
		if (info == null) {
			return "    thread is gone\n";
		}
		return of(info.getThreadState(), info.getLockName(), info.getLockOwnerName(), info.getStackTrace(), maxFrames);
	}
}
