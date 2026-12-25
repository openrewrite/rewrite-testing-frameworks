/*
 * Copyright 2026 the original author or authors.
 * <p>
 * Licensed under the Moderne Source Available License (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 * <p>
 * https://docs.moderne.io/licensing/moderne-source-available-license
 * <p>
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.openrewrite.java.testing.hamcrest;

import org.junit.jupiter.api.Test;
import org.openrewrite.java.tree.JavaType;

import static java.util.Collections.singletonList;
import static org.assertj.core.api.Assertions.assertThat;
import static org.openrewrite.java.tree.JavaType.GenericTypeVariable.Variance.COVARIANT;

class MatchersOfMatchersTest {

    /**
     * The type of {@code id.get()} on an {@code EnumId<?>} declared {@code EnumId<E extends Enum<E>>} is a wildcard
     * bounded by an {@code Enum} of that same wildcard, as an LST's types link it.
     */
    private static JavaType.GenericTypeVariable wildcardBoundedByItself() {
        JavaType.GenericTypeVariable wildcard = new JavaType.GenericTypeVariable(null, "?", COVARIANT, null);
        JavaType.Parameterized enumOfWildcard = new JavaType.Parameterized(null,
                JavaType.ShallowClass.build("java.lang.Enum"), singletonList(wildcard));
        return wildcard.unsafeSet("?", COVARIANT, singletonList(enumOfWildcard));
    }

    @Test
    void typeThatRefersToItselfWithoutAMatcherIsItself() {
        JavaType.GenericTypeVariable wildcard = wildcardBoundedByItself();

        assertThat(MatchersOfMatchers.consumerOf(wildcard)).isSameAs(wildcard);
        assertThat(MatchersOfMatchers.mentionsMatcher(wildcard)).isFalse();
    }

    @Test
    void matcherOfATypeThatRefersToItselfBecomesAConsumer() {
        JavaType.Parameterized matcher = new JavaType.Parameterized(null,
                JavaType.ShallowClass.build("org.hamcrest.Matcher"), singletonList(wildcardBoundedByItself()));

        JavaType consumer = MatchersOfMatchers.consumerOf(matcher);

        assertThat(consumer).isInstanceOf(JavaType.Parameterized.class);
        assertThat(((JavaType.Parameterized) consumer).getFullyQualifiedName()).isEqualTo("java.util.function.Consumer");
    }
}
