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

package walkingkooka.environment;

import walkingkooka.CanBeEmpty;
import walkingkooka.Cast;
import walkingkooka.HasCharset;
import walkingkooka.ToStringBuilder;
import walkingkooka.UsesToStringBuilder;
import walkingkooka.collect.map.Maps;
import walkingkooka.collect.set.Sets;
import walkingkooka.currency.HasCurrency;
import walkingkooka.environment.convert.EnvironmentConverterContext;
import walkingkooka.io.FileExtension;
import walkingkooka.io.HasFileExtension;
import walkingkooka.logging.CanLog;
import walkingkooka.logging.CanLogs;
import walkingkooka.logging.HasLoggingLevel;
import walkingkooka.logging.LoggingLevel;
import walkingkooka.net.email.EmailAddress;
import walkingkooka.net.header.HasContentType;
import walkingkooka.net.header.MediaType;
import walkingkooka.text.BinaryTextContext;
import walkingkooka.text.CharSequences;
import walkingkooka.text.HasIndentation;
import walkingkooka.text.HasLineEnding;
import walkingkooka.text.Indentation;
import walkingkooka.text.LineEnding;
import walkingkooka.text.printer.IndentingPrinter;
import walkingkooka.text.printer.TreePrintable;
import walkingkooka.util.HasLocale;

import java.nio.charset.Charset;
import java.time.ZoneOffset;
import java.util.Currency;
import java.util.Locale;
import java.util.Map;
import java.util.Map.Entry;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * An immutable store of {@link EnvironmentValueName} and values.
 */
public final class Environment implements BinaryTextContext,
    CanBeEmpty,
    EnvironmentLike,
    HasCharset,
    HasContentType,
    HasCurrency,
    HasEnvironment,
    HasEnvironmentContext,
    HasFileExtension,
    HasIndentation,
    HasLineEnding,
    HasLocale,
    HasLoggingLevel,
    HasTimeOffset,
    HasUser,
    TreePrintable,
    UsesToStringBuilder {

    /**
     * The separator to be used between a {@link EnvironmentValueName} and value when converting an {@link String} to {@link Environment}.
     */
    public final static String SEPARATOR = "=";

    /**
     * An new and empty {@link Environment}.
     */
    public static Environment empty() {
        return new Environment(
            Maps.sorted(),
            CanLogs.nullCanLog()
        );
    }

    private Environment(final Map<EnvironmentValueName<?>, Object> values,
                        final CanLog canLog) {
        super();

        this.values = values;
        this.canLog = canLog;
    }

    public <T> Optional<T> get(final EnvironmentValueName<T> name) {
        Objects.requireNonNull(name, "name");

        return Optional.ofNullable(
            name.cast(
                this.values.get(name)
            )
        );
    }

    public <T> T getOrFail(final EnvironmentValueName<T> name) {
        return this.get(name)
            .orElseThrow(() -> name.missingEnvironmentValueException());
    }

    public <T> Environment set(final EnvironmentValueName<T> name,
                               final T value) {
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(value, "value");

        final Map<EnvironmentValueName<?>, Object> values = Maps.sorted();
        values.putAll(this.values);
        values.put(
            name,
            value
        );

        return this.setValues(values);
    }

    public <T> Environment remove(final EnvironmentValueName<T> name) {
        Objects.requireNonNull(name, "name");

        final Map<EnvironmentValueName<?>, Object> values = Maps.sorted();
        values.putAll(this.values);
        values.remove(name);

        return this.setValues(values);
    }

    private Environment setValues(final Map<EnvironmentValueName<?>, Object> values) {
        return this.values.equals(values) ?
            this :
            new Environment(
                values,
                this.canLog
            );
    }

    public Set<EnvironmentValueName<?>> names() {
        return Sets.readOnly(
            this.values.keySet()
        );
    }

    // EnvironmentEnvironmentContext
    final Map<EnvironmentValueName<?>, Object> values;

    /**
     * Serializes all the values into {@link String}, converting names and values into {@link String}
     * separated by {@link #SEPARATOR} with each on a new line.
     */
    public String text(final EnvironmentConverterContext context) {
        Objects.requireNonNull(context, "context");

        final StringBuilder b = new StringBuilder();
        final LineEnding lineEnding = context.lineEnding();

        for (final EnvironmentValueName<?> name : this.names()) {
            final Object value = this.get(name)
                .orElse(null);

            // currency=AUD <LineEnding>
            if (null != value) {
                b.append(
                        context.convertOrFail(
                            name,
                            String.class
                        )
                    ).append(Environment.SEPARATOR)
                    .append(
                        CharSequences.quoteIfNecessary(
                            context.convertOrFail(
                                value,
                                String.class
                            )
                        )
                    );
                b.append(lineEnding);
            }
        }

        return b.toString();
    }

    // CanBeEmpty.......................................................................................................

    @Override
    public boolean isEmpty() {
        return this.values.isEmpty();
    }

    // HasCharset.......................................................................................................

    @Override
    public Charset charset() {
        return this.getOrFail(EnvironmentValueName.CHARSET);
    }

    // HasCurrency......................................................................................................

    @Override
    public Currency currency() {
        return this.getOrFail(EnvironmentValueName.CURRENCY);
    }

    // HasIndentation...................................................................................................

    @Override
    public Indentation indentation() {
        return this.getOrFail(EnvironmentValueName.INDENTATION);
    }

    // HasLineEnding....................................................................................................

    @Override
    public LineEnding lineEnding() {
        return this.getOrFail(EnvironmentValueName.LINE_ENDING);
    }
    
    // HasLocale........................................................................................................

    @Override
    public Locale locale() {
        return this.getOrFail(EnvironmentValueName.LOCALE);
    }

    // HasLoggingLevel........................................................................................................

    @Override
    public LoggingLevel loggingLevel() {
        return this.getOrFail(EnvironmentValueName.LOGGING_LEVEL);
    }

    // HasTimeOffset....................................................................................................

    @Override
    public ZoneOffset timeOffset() {
        return this.getOrFail(EnvironmentValueName.TIME_OFFSET);
    }

    // HasUser..........................................................................................................

    @Override
    public Optional<EmailAddress> user() {
        return this.get(EnvironmentValueName.USER);
    }

    // Object...........................................................................................................

    @Override
    public int hashCode() {
        return this.values.hashCode();
    }

    @Override
    public boolean equals(final Object other) {
        return this == other ||
            other instanceof Environment &&
                this.equals0(Cast.to(other));
    }

    private boolean equals0(final Environment other) {
        return this.values.equals(other.values);
    }

    @Override
    public String toString() {
        return ToStringBuilder.buildFrom(this);
    }

    // UsesToStringBuilder..............................................................................................

    @Override
    public void buildToString(final ToStringBuilder builder) {
        builder.append("{");
        {
            builder.value(this.values);
        }
        builder.append("}");
    }

    // HasContentType...................................................................................................

    public final static MediaType CONTENT_TYPE = MediaType.TEXT_ENV;

    @Override
    public Optional<MediaType> contentType() {
        return Optional.of(CONTENT_TYPE);
    }

    // HasEnvironment...................................................................................................

    @Override
    public Environment environment() {
        return this;
    }

    // HasEnvironmentContext............................................................................................

    @Override
    public EnvironmentContext environmentContext() {
        return EnvironmentEnvironmentContext.with(
            this,
            this.canLog
        );
    }

    // setLoggingContext................................................................................................

    public Environment setCanLog(final CanLog canLog) {
        Objects.requireNonNull(canLog, "canLog");

        return this.canLog.equals(canLog) ?
            this :
            new Environment(
                this.values,
                canLog
            );
    }

    private final CanLog canLog;

    // HasFileExtension.................................................................................................

    public final static FileExtension FILE_EXTENSION = FileExtension.ENV;

    @Override
    public Optional<FileExtension> fileExtension() {
        return Optional.of(FILE_EXTENSION);
    }

    // EnvironmentLike..................................................................................................

    @Override
    public <T> Optional<T> environmentValue(final EnvironmentValueName<T> name) {
        return this.get(name);
    }

    // TreePrintable....................................................................................................

    @Override
    public void printTree(final IndentingPrinter printer) {
        printer.println(this.getClass().getSimpleName());
        printer.indent();
        {
            for (final Entry<EnvironmentValueName<?>, Object> nameAndValue : this.values.entrySet()) {
                printer.println(nameAndValue.getKey().value());
                printer.indent();
                {
                    TreePrintable.printTreeOrToString(
                        nameAndValue.getValue(),
                        printer
                    );
                }
                printer.outdent();
            }
        }
        printer.outdent();
    }
}
