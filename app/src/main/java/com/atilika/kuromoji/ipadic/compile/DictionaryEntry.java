/**
 * Copyright © 2010-2015 Atilika Inc. and contributors (see CONTRIBUTORS.md)
 *
 * Licensed under the Apache License, Version 2.0 (the "License"); you may
 * not use this file except in compliance with the License.  A copy of the
 * License is distributed with this work in the LICENSE.md file.  You may
 * also obtain a copy of the License from
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package com.atilika.kuromoji.ipadic.compile;

/**
 * Only the constants the runtime tokenizer and token read. The compile-side entry class is not
 * bundled: HyperChanger ships the compiled IPADIC the release jar carries, never compiles one.
 */
public class DictionaryEntry {

    public static final int TOTAL_FEATURES = 9;

    public static final int READING_FEATURE = 7;

    public static final int PART_OF_SPEECH_FEATURE = 0;

    public static final int PART_OF_SPEECH_LEVEL_1 = 4;

    public static final int PART_OF_SPEECH_LEVEL_2 = 5;

    public static final int PART_OF_SPEECH_LEVEL_3 = 6;

    public static final int PART_OF_SPEECH_LEVEL_4 = 7;

    public static final int CONJUGATION_TYPE = 8;

    public static final int CONJUGATION_FORM = 9;

    public static final int BASE_FORM = 10;

    public static final int READING = 11;

    public static final int PRONUNCIATION = 12;
}
