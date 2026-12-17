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
import walkingkooka.InvalidCharacterException;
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
import walkingkooka.text.Ascii;
import walkingkooka.text.BinaryTextContext;
import walkingkooka.text.CharSequences;
import walkingkooka.text.HasIndentation;
import walkingkooka.text.HasLineEnding;
import walkingkooka.text.Indentation;
import walkingkooka.text.LineEnding;
import walkingkooka.text.cursor.TextCursor;
import walkingkooka.text.cursor.TextCursorLineInfo;
import walkingkooka.text.cursor.TextCursorSavePoint;
import walkingkooka.text.cursor.TextCursors;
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

    // parse............................................................................................................

    public final static char COMMENT = '#';

    private final static char BACKSLASH = '\\';

    private final static char BELL = Ascii.BELL;

    private final static char FORM_FEED = '\f';

    private final static char SPACES = ' ';

    private final static char TAB = '\t';

    private final static char CR = '\r';

    private final static char NL = '\n';

    private final static char SINGLE_QUOTE = '\'';

    private final static char DOUBLE_QUOTE = '"';

    private final static char ASSIGNMENT = '=';

    public static Environment parse(final String text,
                                    final EnvironmentConverterContext context) {
        Objects.requireNonNull(text, "text");
        Objects.requireNonNull(context, "context");

        final int MODE_TOKEN_START_OF_LINE = 1;

        final int MODE_TOKEN_COMMENT = 2;
        final int MODE_TOKEN_COMMENT_CR = 3;

        final int MODE_TOKEN_SPACES = 4;
        final int MODE_TOKEN_SPACES_CR = 5;

        final int MODE_TOKEN_KEY = 6;
        final int MODE_TOKEN_KEY_SPACES = 7;

        final int MODE_TOKEN_ASSIGNMENT_SPACES = 8;

        final int MODE_TOKEN_RAW_VALUE = 9;
        final int MODE_TOKEN_SINGLE_QUOTED_VALUE = 10;
        final int MODE_TOKEN_DOUBLE_QUOTED_VALUE = 11;
        final int MODE_TOKEN_QUOTED_VALUE_AFTER = 12;

        final TextCursor textCursor = TextCursors.charSequence(text);
        TextCursorSavePoint start = null;

        int tokenMode = MODE_TOKEN_START_OF_LINE;

        StringBuilder b = null;

        final int MODE_CHAR = 1;
        final int MODE_CHAR_BACKSPACES_ESCAPING = 2;
        final int MODE_CHAR_BACKSPACES_ESCAPING_CR = 3;
        final int MODE_CHAR_BACKSPACES_ESCAPING_NL = 4;
        final int MODE_CHAR_UNICODE_0 = 5;
        final int MODE_CHAR_UNICODE_1 = 6;
        final int MODE_CHAR_UNICODE_2 = 7;
        final int MODE_CHAR_UNICODE_3 = 8;

        int unicodeChar = 0;
        int charMode = MODE_CHAR;

        Environment environment = Environment.empty();

        EnvironmentValueName<?> name = null;

        while (textCursor.isNotEmpty()) {
            final char c = textCursor.at();

            switch (tokenMode) {
                case MODE_TOKEN_START_OF_LINE:
                    switch (c) {
                        case COMMENT:
                            tokenMode = MODE_TOKEN_COMMENT;
                            textCursor.next();
                            break;
                        case FORM_FEED:
                        case SPACES:
                        case TAB:
                            tokenMode = MODE_TOKEN_SPACES;
                            textCursor.next();
                            break;
                        default:
                            // try again in new mode will consume $c
                            tokenMode = MODE_TOKEN_KEY;
                            b = new StringBuilder();
                            break;
                    }
                    break;
                case MODE_TOKEN_COMMENT:
                    switch (c) {
                        case CR:
                            // could be followed by NL
                            tokenMode = MODE_TOKEN_COMMENT_CR;
                            textCursor.next();
                            break;
                        case NL:
                            tokenMode = MODE_TOKEN_START_OF_LINE;
                            textCursor.next();
                            break;
                        default:
                            // continue consuming comment
                            break;
                    }
                    break;
                case MODE_TOKEN_COMMENT_CR:
                case MODE_TOKEN_SPACES_CR:
                    switch (c) {
                        case NL:
                            textCursor.next();
                            break;
                        default:
                            // dont advance TextCursor try current character again
                            break;
                    }
                    tokenMode = MODE_TOKEN_START_OF_LINE;
                    break;
                case MODE_TOKEN_SPACES:
                    switch (c) {
                        case FORM_FEED:
                        case SPACES:
                        case TAB:
                            textCursor.next();
                            break;
                        case CR:
                            textCursor.next();
                            tokenMode = MODE_TOKEN_SPACES_CR;
                            break;
                        case NL:
                            textCursor.next();
                            tokenMode = MODE_TOKEN_START_OF_LINE;
                            break;
                        default:
                            // dont advance try again with first key character
                            tokenMode = MODE_TOKEN_KEY;
                            start = textCursor.save();
                            b = new StringBuilder();
                            break;
                    }
                    break;
                case MODE_TOKEN_KEY:
                    switch (c) {
                        case ASSIGNMENT:
                            name = parseEnvironmentValueName(
                                b,
                                start,
                                context
                            );
                            b = null;
                            textCursor.next();
                            tokenMode = MODE_TOKEN_ASSIGNMENT_SPACES;
                            break;
                        case FORM_FEED:
                        case SPACES:
                        case TAB:
                            name = parseEnvironmentValueName(
                                b,
                                start,
                                context
                            );
                            b = null;
                            textCursor.next();
                            tokenMode = MODE_TOKEN_KEY_SPACES;
                            break;
                        default:
                            break;
                    }
                    break;
                case MODE_TOKEN_KEY_SPACES:
                    switch (c) {
                        case ASSIGNMENT:
                            // dont advance try again
                            tokenMode = MODE_TOKEN_ASSIGNMENT_SPACES;
                            textCursor.next();
                            break;
                        case FORM_FEED:
                        case SPACES:
                        case TAB:
                            textCursor.next();
                            break;
                        default:
                            throw textCursor.lineInfo()
                                .invalidCharacterException()
                                .orElseThrow();
                    }
                    break;
                case MODE_TOKEN_ASSIGNMENT_SPACES:
                    switch (c) {
                        case FORM_FEED:
                        case SPACES:
                        case TAB:
                        case CR:
                        case NL:
                            textCursor.next(); // skip
                            break;
                        case SINGLE_QUOTE:
                            tokenMode = MODE_TOKEN_SINGLE_QUOTED_VALUE;
                            charMode = MODE_CHAR;
                            b = new StringBuilder();
                            break;
                        case DOUBLE_QUOTE:
                            tokenMode = MODE_TOKEN_DOUBLE_QUOTED_VALUE;
                            charMode = MODE_CHAR;
                            b = new StringBuilder();
                            break;
                        default:
                            tokenMode = MODE_TOKEN_RAW_VALUE;
                            charMode = MODE_CHAR;
                            b = new StringBuilder();
                            break;
                    }
                    break;
                case MODE_TOKEN_RAW_VALUE:
                case MODE_TOKEN_SINGLE_QUOTED_VALUE:
                case MODE_TOKEN_DOUBLE_QUOTED_VALUE:
                    break;
                case MODE_TOKEN_QUOTED_VALUE_AFTER:
                    switch (c) {
                        case FORM_FEED:
                        case SPACES:
                        case TAB:
                            textCursor.next();
                            break;
                        case CR:
                        case NL:
                            textCursor.next();
                            tokenMode = MODE_TOKEN_START_OF_LINE;
                            break;
                        default:
                            throw textCursor.lineInfo()
                                .invalidCharacterException()
                                .orElseThrow();
                    }
                    break;
                default:
                    throw new IllegalStateException("Invalid tokenMode: " + tokenMode);
            }

            switch (tokenMode) {
                case MODE_TOKEN_KEY:
                case MODE_TOKEN_RAW_VALUE:
                case MODE_TOKEN_SINGLE_QUOTED_VALUE:
                case MODE_TOKEN_DOUBLE_QUOTED_VALUE: {
                    switch (charMode) {
                        case MODE_CHAR:
                            switch (c) {
                                case CR:
                                case NL:
                                    if (MODE_TOKEN_RAW_VALUE == tokenMode) {
                                        environment = environment.rawStringValue(
                                            name,
                                            b,
                                            context
                                        );
                                        tokenMode = MODE_TOKEN_START_OF_LINE;
                                        name = null;
                                        b = null;
                                        break;
                                    } else {
                                        b.append(c);
                                    }
                                    break;
                                case BACKSLASH:
                                    charMode = MODE_CHAR_BACKSPACES_ESCAPING;
                                    break;
                                case SINGLE_QUOTE:
                                    if (MODE_TOKEN_SINGLE_QUOTED_VALUE == tokenMode && b.length() > 0) {
                                        environment = environment.setStringEnvironmentValue(
                                            name,
                                            //b.substring(1), // remove opening quote
                                            b.toString(),
                                            context
                                        );
                                        tokenMode = MODE_TOKEN_QUOTED_VALUE_AFTER;
                                        b = null;
                                        name = null;
                                        break;
                                    }
                                    break;
                                case DOUBLE_QUOTE:
                                    if (MODE_TOKEN_DOUBLE_QUOTED_VALUE == tokenMode && b.length() > 0) {
                                        environment = environment.setStringEnvironmentValue(
                                            name,
                                            b.toString(),
                                            context
                                        );
                                        tokenMode = MODE_TOKEN_QUOTED_VALUE_AFTER;
                                        b = null;
                                        name = null;
                                        break;
                                    }
                                    break;
                                default:
                                    b.append(c);
                                    break;
                            }
                            break;
                        case MODE_CHAR_BACKSPACES_ESCAPING:
                            switch (c) {
                                case 'b':
                                    b.append(BELL);
                                    charMode = MODE_CHAR;
                                    break;
                                case 'f':
                                    b.append(FORM_FEED);
                                    charMode = MODE_CHAR;
                                    break;
                                case 'n':
                                    b.append(NL);
                                    charMode = MODE_CHAR;
                                    break;
                                case 'r':
                                    b.append(CR);
                                    charMode = MODE_CHAR;
                                    break;
                                case 't':
                                    b.append(TAB);
                                    charMode = MODE_CHAR;
                                    break;
                                case 'u':
                                    charMode = MODE_CHAR_UNICODE_0;
                                    break;
                                case BACKSLASH:
                                    b.append(c);
                                    charMode = MODE_CHAR;
                                    break;
                                case CR:
                                    b.append(c);
                                    charMode = MODE_CHAR_BACKSPACES_ESCAPING_CR;
                                    break;
                                case NL:
                                    b.append(c);
                                    charMode = MODE_CHAR_BACKSPACES_ESCAPING_NL;
                                    break;
                                default:
                                    b.append(c);
                                    charMode = MODE_CHAR;
                                    break;
                            }
                            break;
                        case MODE_CHAR_BACKSPACES_ESCAPING_CR:
                            b.append(c);
                            charMode = MODE_CHAR;
                            break;
                        case MODE_CHAR_BACKSPACES_ESCAPING_NL:
                            b.append(c);
                            charMode = MODE_CHAR;
                            break;
                        case MODE_CHAR_UNICODE_0:
                            unicodeChar = nextUnicodeDigit(
                                c,
                                textCursor,
                                unicodeChar
                            );
                            charMode = MODE_CHAR_UNICODE_1;
                            break;
                        case MODE_CHAR_UNICODE_1:
                            unicodeChar = nextUnicodeDigit(
                                c,
                                textCursor,
                                unicodeChar
                            );
                            charMode = MODE_CHAR_UNICODE_2;
                            break;
                        case MODE_CHAR_UNICODE_2:
                            unicodeChar = nextUnicodeDigit(
                                c,
                                textCursor,
                                unicodeChar
                            );
                            charMode = MODE_CHAR_UNICODE_3;
                            break;
                        case MODE_CHAR_UNICODE_3:
                            b.append(
                                (char) nextUnicodeDigit(
                                    c,
                                    textCursor,
                                    unicodeChar
                                )
                            );
                            charMode = MODE_CHAR;
                            unicodeChar = 0;
                            break;
                        default:
                            throw new IllegalStateException("Invalid char mode " + charMode);
                    }
                    textCursor.next();
                }
                default:
                    break;
            }
        }

        switch (tokenMode) {
            case MODE_TOKEN_START_OF_LINE:
            case MODE_TOKEN_COMMENT:
            case MODE_TOKEN_COMMENT_CR:
            case MODE_TOKEN_SPACES: // space might be before key but file is not empty so must be an empty line
            case MODE_TOKEN_SPACES_CR:
            case MODE_TOKEN_QUOTED_VALUE_AFTER:
                // nop
                break;
            case MODE_TOKEN_KEY:
            case MODE_TOKEN_KEY_SPACES:
                throw new IllegalArgumentException("Missing value after name");
            case MODE_TOKEN_ASSIGNMENT_SPACES: // <-- empty value
            case MODE_TOKEN_RAW_VALUE:
                environment = environment.rawStringValue(
                    name,
                    b,
                    context
                );
                break;
            case MODE_TOKEN_SINGLE_QUOTED_VALUE:
                throw new IllegalArgumentException("Missing terminating \'\'\'");
            case MODE_TOKEN_DOUBLE_QUOTED_VALUE:
                throw new IllegalArgumentException("Missing terminating \'\"\'");
            default:
                throw new IllegalArgumentException("Invalid token mode " + tokenMode);
        }

        return environment;
    }

    private static EnvironmentValueName<?> parseEnvironmentValueName(final CharSequence text,
                                                                     final TextCursorSavePoint start,
                                                                     final EnvironmentConverterContext context) {
        try {
            return context.parseEnvironmentValueName(
                text.toString()
            );
        } catch (final InvalidCharacterException cause) {
            final TextCursorLineInfo lineInfo = start.lineInfo();

            // FIX column and line and then rethrow
            throw cause.setColumnAndLine(
                lineInfo.column() + cause.position() - 1,
                lineInfo.lineNumber()
            );
        }
    }

    private static int nextUnicodeDigit(final char c,
                                        final TextCursor text,
                                        final int unicode) {
        return unicode * 16 +
            digit(
                c,
                text
            );
    }

    private static int digit(final char c,
                             final TextCursor text) {
        final int value;

        switch (c) {
            case '0':
            case '1':
            case '2':
            case '3':
            case '4':
            case '5':
            case '6':
            case '7':
            case '8':
            case '9':
                value = c - '0';
                break;
            case 'A':
            case 'B':
            case 'C':
            case 'D':
            case 'E':
            case 'F':
                value = 10 + c - 'A';
                break;
            case 'a':
            case 'b':
            case 'c':
            case 'd':
            case 'e':
            case 'f':
                value = 10 + c - 'a';
                break;
            default:
                throw new InvalidCharacterException(
                    text.text(),
                    text.lineInfo()
                        .textOffset()
                );
        }

        return value;
    }

    /**
     * Special case unquoted or raw values because they need to be trimmed of whitespace before and after.
     */
    private Environment rawStringValue(final EnvironmentValueName<?> name,
                                       final StringBuilder text,
                                       final EnvironmentConverterContext context) {
        return this.setStringEnvironmentValue(
            name,
            // will be null if there is no value after equals sign
            null == text ?
                "" :
                text.toString()
                    .trim(), // remove leading '='' and trim
            context
        );
    }


    private Environment setStringEnvironmentValue(final EnvironmentValueName<?> name,
                                                  final String text,
                                                  final EnvironmentConverterContext context) {
        return this.set(
            name,
            Cast.to(
                context.convertOrFail(
                    text,
                    name.type()
                )
            )
        );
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
