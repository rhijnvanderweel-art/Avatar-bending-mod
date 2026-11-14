package com.avatarbending;
/** A stand-in for the mod class: only its logger (tools/koizilla_frames). */
public class AvatarBending {
	public static final Log LOGGER = new Log();
	public static class Log { public void warn(String f, Object... a) { System.out.println("WARN " + f + " " + java.util.Arrays.toString(a)); } }
}
