/*
 * Copyright 2025 Miroslav Pokorny (github.com/mP1)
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

package walkingkooka.environment.expression.function;

import org.junit.jupiter.api.Test;
import walkingkooka.Cast;
import walkingkooka.collect.list.Lists;
import walkingkooka.environment.HasUserTesting;
import walkingkooka.environment.expression.EnvironmentExpressionEvaluationContext;
import walkingkooka.environment.expression.FakeEnvironmentExpressionEvaluationContext;
import walkingkooka.net.email.EmailAddress;

import java.util.Objects;
import java.util.Optional;

public final class EnvironmentExpressionFunctionSetUserTest extends EnvironmentExpressionFunctionTestCase<EnvironmentExpressionFunctionSetUser<EnvironmentExpressionEvaluationContext>, Void>
    implements HasUserTesting {

    @Test
    public void testApply() {
        final EnvironmentExpressionEvaluationContext context = this.createContext();

        this.userAndCheck(
            context,
            USER
        );

        this.applyAndCheck(
            Lists.of(DIFFERENT_USER),
            context,
            null
        );

        this.userAndCheck(
            context,
            DIFFERENT_USER
        );
    }

    @Override
    public EnvironmentExpressionFunctionSetUser<EnvironmentExpressionEvaluationContext> createBiFunction() {
        return EnvironmentExpressionFunctionSetUser.instance();
    }

    @Override
    public int minimumParameterCount() {
        return 0;
    }

    @Override
    public EnvironmentExpressionEvaluationContext createContext() {
        return new FakeEnvironmentExpressionEvaluationContext() {
            @Override
            public Optional<EmailAddress> user() {
                return this.user;
            }

            @Override
            public void setUser(final Optional<EmailAddress> user) {
                Objects.requireNonNull(user, "user");
                this.user = user;
            }

            private Optional<EmailAddress> user = OPTIONAL_USER;
        };
    }

    // class............................................................................................................

    @Override
    public Class<EnvironmentExpressionFunctionSetUser<EnvironmentExpressionEvaluationContext>> type() {
        return Cast.to(EnvironmentExpressionFunctionSetUser.class);
    }
}
