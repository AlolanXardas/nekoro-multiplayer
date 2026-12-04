package dev.xardas.nekoromultiplayer;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** The client asks for a Tab mode's data; the server answers with it. */
public final class TabPayloads {
    public static final int MODE_SERVER = 1;
    public static final int MODE_STATS = 2;
    /** Nekoro RPG: the total level; one skill is MODE_RPG_SKILL + the skill's index in RpgApi.skillIds(). */
    public static final int MODE_RPG_TOTAL = 3;
    /** Cobblemon: Pokedex, catches, battles and more of every player. */
    public static final int MODE_POKEMON = 4;
    public static final int MODE_RPG_SKILL = 100;

    private TabPayloads() { }

    public record Request(int mode) implements CustomPacketPayload {
        public static final Type<Request> TYPE = new Type<>(NekoroMultiplayer.id("tab_request"));
        public static final StreamCodec<FriendlyByteBuf, Request> STREAM_CODEC =
                StreamCodec.composite(ByteBufCodecs.VAR_INT, Request::mode, Request::new);

        @Override
        public Type<Request> type() {
            return TYPE;
        }
    }

    public record Data(int mode, CompoundTag data) implements CustomPacketPayload {
        public static final Type<Data> TYPE = new Type<>(NekoroMultiplayer.id("tab_data"));
        public static final StreamCodec<FriendlyByteBuf, Data> STREAM_CODEC =
                StreamCodec.composite(ByteBufCodecs.VAR_INT, Data::mode, ByteBufCodecs.COMPOUND_TAG, Data::data, Data::new);

        @Override
        public Type<Data> type() {
            return TYPE;
        }
    }
}
