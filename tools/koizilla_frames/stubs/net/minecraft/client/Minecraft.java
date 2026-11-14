package net.minecraft.client;

import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;

import net.minecraft.resources.Identifier;

/** A stand-in: resources are read from the folder named by the system property {@code assets}. */
public class Minecraft {
	public static Minecraft getInstance() {
		return new Minecraft();
	}

	public Res getResourceManager() {
		return new Res();
	}

	public static class Res {
		public InputStream open(Identifier id) throws IOException {
			return new FileInputStream(System.getProperty("assets") + "/" + id.namespace() + "/" + id.path());
		}
	}
}
