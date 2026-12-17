/*
 * Copyright 2024 Miroslav Pokorny (github.com/mP1)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 *
 */

package walkingkooka.environment.convert;

import walkingkooka.Cast;
import walkingkooka.convert.TextToTryingShortCircuitingConverter;
import walkingkooka.environment.Environment;
import walkingkooka.environment.EnvironmentValueName;

/**
 * A {@link walkingkooka.convert.Converter} that converts a {@link String} or text like value into a {@link EnvironmentValueName} using {@link EnvironmentConverterContext#parseEnvironmentValueName(String)}.
 */
final class EnvironmentConverterTextToEnvironment<C extends EnvironmentConverterContext> extends EnvironmentConverter<C>
    implements TextToTryingShortCircuitingConverter<C> {

    /**
     * Type-safe getter.
     */
    static <C extends EnvironmentConverterContext> EnvironmentConverterTextToEnvironment<C> instance() {
        return Cast.to(INSTANCE);
    }

    /**
     * Singleton
     */
    private final static EnvironmentConverterTextToEnvironment<?> INSTANCE = new EnvironmentConverterTextToEnvironment<>();

    @Override
    public boolean isTargetType(final Object value,
                                final Class<?> type,
                                final C context) {
        return Environment.class == type;
    }

    @Override
    public Object parseText(final String text,
                            final Class<?> type,
                            final C context) {
        return Environment.parse(
            text,
            context
        );
    }

    @Override
    public String toString() {
        return TEXT + " to " + Environment.class.getSimpleName();
    }
}
