package com.void2.simplemusicplayer.platform;

import com.void2.simplemusicplayer.config.Option;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.config.ModConfig;

import java.util.function.Predicate;

/** The config of the mod loader. */
public final class ConfigFile {
    private final ForgeConfigSpec spec;

    private ConfigFile(ForgeConfigSpec spec) {
        this.spec = spec;
    }

    void register(ModLoadingContext context) {
        context.registerConfig(ModConfig.Type.CLIENT, spec);
    }

    public void save() {
        spec.save();
    }

    private record Entry<T>(ForgeConfigSpec.ConfigValue<T> value) implements Option<T> {
        @Override
        public T get() {
            return value.get();
        }

        @Override
        public void set(T changed) {
            value.set(changed);
        }

        @Override
        public T initial() {
            return value.getDefault();
        }
    }

    public static final class Builder {
        private final ForgeConfigSpec.Builder builder = new ForgeConfigSpec.Builder();

        /** Explains the option or the group that comes next. */
        public Builder comment(String... lines) {
            builder.comment(lines);
            return this;
        }

        public void push(String group) {
            builder.push(group);
        }

        public void pop() {
            builder.pop();
        }

        public Option<Boolean> define(String name, boolean initial) {
            return new Entry<>(builder.define(name, initial));
        }

        public Option<String> define(String name, String initial) {
            return define(name, initial, text -> true);
        }

        public Option<String> define(String name, String initial, Predicate<String> valid) {
            return new Entry<>(builder.define(name, initial, value -> value instanceof String text && valid.test(text)));
        }

        public <T extends Enum<T>> Option<T> defineEnum(String name, T initial) {
            return new Entry<>(builder.defineEnum(name, initial));
        }

        public ConfigFile build() {
            return new ConfigFile(builder.build());
        }
    }
}
