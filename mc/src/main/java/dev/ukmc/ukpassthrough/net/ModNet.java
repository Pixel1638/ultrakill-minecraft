package dev.ukmc.ukpassthrough.net;

import dev.ukmc.ukpassthrough.UKPassthrough;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;

public final class ModNet {
	public static final int PROTOCOL = 5;
	public static final int LONGEST = 30_000;

	public static final ResourceLocation TO_SERVER_ID = new ResourceLocation(UKPassthrough.ID, "to_server");
	public static final ResourceLocation TO_CLIENT_ID = new ResourceLocation(UKPassthrough.ID, "to_client");

	public record ToServer(String json) {
		public FriendlyByteBuf toBuf() {
			FriendlyByteBuf buf = PacketByteBufs.create();
			buf.writeUtf(json, LONGEST);
			return buf;
		}

		public static ToServer fromBuf(FriendlyByteBuf buf) {
			return new ToServer(buf.readUtf(LONGEST));
		}
	}

	public record ToClient(String json) {
		public FriendlyByteBuf toBuf() {
			FriendlyByteBuf buf = PacketByteBufs.create();
			buf.writeUtf(json, 1 << 20);
			return buf;
		}

		public static ToClient fromBuf(FriendlyByteBuf buf) {
			return new ToClient(buf.readUtf(1 << 20));
		}
	}

	private ModNet() {
	}

	public static void register() {
		// В 1.20.1 каналы не требуют предварительной регистрации
	}
}
