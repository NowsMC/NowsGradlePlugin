/*
 * Copyright 2026 TamKungZ_ (Nows MC — https://nows.space)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package space.nows.gradle;

import java.io.IOException;
import java.io.InputStream;
import java.util.Properties;

final class NowsGradlePluginDefaults {
    private NowsGradlePluginDefaults() {
    }

    static String nowsVersion() {
        return property("nows.version", "12.0.0");
    }

    static String gebCoreVersion() {
        return property("geb.core.version", "0.5.4");
    }

    static String gebProcessorVersion() {
        return property("geb.processor.version", "0.4.9");
    }

    static String nettyVersion() {
        return property("netty.version", "4.2.15.Final");
    }

    static String mixinVersion() {
        return property("mixin.version", "0.8.7");
    }

    static String moshiVersion() {
        return property("moshi.version", "1.15.2");
    }

    static String kdl4jVersion() {
        return property("kdl4j.version", "1.0.1");
    }

    static String brigadierVersion() {
        return property("brigadier.version", "1.3.10");
    }

    static String datafixerupperVersion() {
        return property("datafixerupper.version", "10.0.21");
    }

    static String fastutilVersion() {
        return property("fastutil.version", "8.5.18");
    }

    private static String property(String key, String fallback) {
        Properties defaults = new Properties();
        try (InputStream input = NowsGradlePluginDefaults.class.getResourceAsStream(
                "/META-INF/nows/gradle-plugin/defaults.properties")) {
            if (input != null) {
                defaults.load(input);
            }
        } catch (IOException ignored) {
            return fallback;
        }
        return defaults.getProperty(key, fallback).trim();
    }
}
