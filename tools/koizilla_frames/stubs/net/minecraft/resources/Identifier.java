package net.minecraft.resources;
/** A stand-in for resource ids (tools/koizilla_frames). */
public record Identifier(String namespace, String path) {
	public static Identifier fromNamespaceAndPath(String n, String p) { return new Identifier(n, p); }
}
