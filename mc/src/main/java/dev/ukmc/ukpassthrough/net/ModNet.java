package dev.ukmc.ukpassthrough.net;

import dev.ukmc.ukpassthrough.UKPassthrough;
import io.netty.buffer.ByteBuf;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * The mod's own messages between a player's client and the server (round 34, online multiplayer). Until then the client reached
 * into the integrated server in the same JVM, and there was only ever one player; now every player's ULTRAKILL talks to its own
 * client, and the client to the server through these, on the host's own world (Open to LAN, Essential, e4mc) and on a dedicated
 * server alike. Each carries one JSON message with a type "t", like the link to ULTRAKILL: the client's side is
 * {@code client.ServerLink}, the server's {@code server.ServerLink}.
 */
public final class ModNet {
	/** Bumped whenever these messages change: a client and a server that don't match say so in the chat (2: round 35's shared enemies; 3: round 35c's shared shots; 4: round 36's PvP setting and enemies handed over; 5: round 37's Steve). */
	public static final int PROTOCOL = 5;
	/** A message's longest JSON (characters): the client may send at most 32 KiB in one payload. */
	public static final int LONGEST = 30_000;

	/** A client's message to the server. */
	public record ToServer(String json) implements CustomPacketPayload {
		public static final Type<ToServer> TYPE = new Type<>(Identifier.fromNamespaceAndPath(UKPassthrough.ID, "to_server"));
		public static final StreamCodec<ByteBuf, ToServer> CODEC = ByteBufCodecs.stringUtf8(LONGEST).map(ToServer::new, ToServer::json);

		@Override
		public Type<ToServer> type() {
			return TYPE;
		}
	}

	/** The server's message to one client. */
	public record ToClient(String json) implements CustomPacketPayload {
		public static final Type<ToClient> TYPE = new Type<>(Identifier.fromNamespaceAndPath(UKPassthrough.ID, "to_client"));
		public static final StreamCodec<ByteBuf, ToClient> CODEC = ByteBufCodecs.stringUtf8(1 << 20).map(ToClient::new, ToClient::json);

		@Override
		public Type<ToClient> type() {
			return TYPE;
		}
	}

	private ModNet() {
	}

	/** At load, on both sides (UKPassthrough.onInitialize). */
	public static void register() {
		PayloadTypeRegistry.serverboundPlay().register(ToServer.TYPE, ToServer.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(ToClient.TYPE, ToClient.CODEC);
	}
}
