/*
 * Copyright 2026 Davils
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
 */

package com.davils.kompress.tar.fixture

internal const val USTAR_SMALL: String =
    "ZGlyL2hlbGxvLnR4dA==!@87!MDAwNjQ0IAAwMDAwMDAgADAwMDAwMCAAMDAwMDAwMDAwMDYgMTM2MDMyNDc2MjUgMDEzNjA" +
        "zACAw!@100!dXN0YXIAMDByb290!@28!d2hlZWw=!@27!MDAwMDAwIAAwMDAwMDAg.aGVsbG8K.ZGlyL2xpbms=!@92!MDAw" +
        "NzU1IAAwMDAwMDAgADAwMDAwMCAAMDAwMDAwMDAwMDAgMTM2MDMyNDc2MjUgMDE0NDYwACAyaGVsbG8udHh0!@91!dXN0YXI" +
        "AMDByb290!@28!d2hlZWw=!@27!MDAwMDAwIAAwMDAwMDAg.."

internal const val USTAR_PREFIX: String =
    "cXFxcXFxcXFxcXFxcXFxcXFxcXFxcXFxcXFxcXFxcXFxcXFxcXFxcXFxcXFxcXFxcXFxcXFxcXFxcXFxLnR4dA==!@36!MDA" +
        "wNjQ0IAAwMDAwMDAgADAwMDAwMCAAMDAwMDAwMDAwMDcgMTM2MDMyNDc2MjUgMDQ1MDY0ACAw!@100!dXN0YXIAMDByb290!" +
        "@28!d2hlZWw=!@27!MDAwMDAwIAAwMDAwMDAgAHByZS9wcHBwcHBwcHBwcHBwcHBwcHBwcHBwcHBwcHBwcHBwcHBwcHBwcHB" +
        "wcHBwcHBwcHBwcHBwcHBwcHBwcHA=.cHJlZml4Cg==.."

internal const val PAX_SMALL: String =
    "ZGlyL1BheEhlYWRlci9oZWxsby50eHQ=!@77!MDAwNjQ0IAAwMDAwMDAgADAwMDAwMCAAMDAwMDAwMDAwNjIgMTM2MDMyNDc" +
        "2MjUgMDE1NTU2ACB4!@100!dXN0YXIAMDByb290!@28!d2hlZWw=!@27!MDAwMDAwIAAwMDAwMDAg.MzAgY3RpbWU9MTc5Nz" +
        "QxNjAxNy41NDk1MjI4NzkKMjAgYXRpbWU9MTU3NzkzMDY0NQo=.ZGlyL2hlbGxvLnR4dA==!@87!MDAwNjQ0IAAwMDAwMDAg" +
        "ADAwMDAwMCAAMDAwMDAwMDAwMDYgMTM2MDMyNDc2MjUgMDEzNjAzACAw!@100!dXN0YXIAMDByb290!@28!d2hlZWw=!@27!" +
        "MDAwMDAwIAAwMDAwMDAg.aGVsbG8K.ZGlyL1BheEhlYWRlci9saW5r!@82!MDAwNzU1IAAwMDAwMDAgADAwMDAwMCAAMDAwM" +
        "DAwMDAwNjEgMTM2MDMyNDc2MjUgMDE0NTc0ACB4!@100!dXN0YXIAMDByb290!@28!d2hlZWw=!@27!MDAwMDAwIAAwMDAwM" +
        "DAg.MjkgY3RpbWU9MTc5NzQxNjAxNC4wOTMyOTYxMwoyMCBhdGltZT0xNTc3OTMwNjQ1Cg==.ZGlyL2xpbms=!@92!MDAwNz" +
        "U1IAAwMDAwMDAgADAwMDAwMCAAMDAwMDAwMDAwMDAgMTM2MDMyNDc2MjUgMDE0NDYwACAyaGVsbG8udHh0!@91!dXN0YXIAM" +
        "DByb290!@28!d2hlZWw=!@27!MDAwMDAwIAAwMDAwMDAg.."

internal const val PAX_LONG: String =
    "ZGlyL1BheEhlYWRlci9kZWVw!@82!MDAwNzU1IAAwMDAwMDAgADAwMDAwMCAAMDAwMDAwMDAwNjIgMTM2MDMyNDc2MjUgMDE" +
        "0NTU1ACB4!@100!dXN0YXIAMDByb290!@28!d2hlZWw=!@27!MDAwMDAwIAAwMDAwMDAg.MzAgY3RpbWU9MTc5NzQxNjAxNy" +
        "41NDk0Njg1ODgKMjAgYXRpbWU9MTU3NzkzMDY0NQo=.ZGlyL2RlZXAv!@91!MDAwNzU1IAAwMDAwMDAgADAwMDAwMCAAMDAw" +
        "MDAwMDAwMDAgMTM2MDMyNDc2MjUgMDEyNjYwACA1!@100!dXN0YXIAMDByb290!@28!d2hlZWw=!@27!MDAwMDAwIAAwMDAw" +
        "MDAg.UGF4SGVhZGVyL25ubm5ubm5ubm5ubm5ubm5ubm5ubm5ubm5ubm5ubm5ubm5ubm5ubm5ubm5ubm5ubm5ubm5ubm5ubm5" +
        "ubm5ubm5ubm5ubm5ubm5ubm5ubm5ubm5ubm5ubgAAADAwMDY0NCAAMDAwMDAwIAAwMDAwMDAgADAwMDAwMDAwMzAxIDEzNjA" +
        "zMjQ3NjI1IDAzNzMxMAAgeA==!@100!dXN0YXIAMDByb290!@28!d2hlZWw=!@27!MDAwMDAwIAAwMDAwMDAgAGRpci9kZWV" +
        "w.MTQzIHBhdGg9ZGlyL2RlZXAvbm5ubm5ubm5ubm5ubm5ubm5ubm5ubm5ubm5ubm5ubm5ubm5ubm5ubm5ubm5ubm5ubm5ubm" +
        "5ubm5ubm5ubm5ubm5ubm5ubm5ubm5ubm5ubm5ubm5ubm5ubm5ubm5ubm5ubm5ubm5ubm5ubm5ubm5ubm5ubm5ubm5uLnR4dA" +
        "ozMCBjdGltZT0xNzk3NDE2MDE3LjU0OTQ0NDcxMwoyMCBhdGltZT0xNTc3OTMwNjQ1Cg==.bm5ubm5ubm5ubm5ubm5ubm5ub" +
        "m5ubm5ubm5ubm5ubm5ubm5ubm5ubm5ubm5ubm5ubm5ubm5ubm5ubm5ubm5ubm5ubm5ubm5ubm5ubm5ubm5ubm5ubm5ubm5ub" +
        "m5ubm5ubm4AADAwMDY0NCAAMDAwMDAwIAAwMDAwMDAgADAwMDAwMDAwMDA1IDEzNjAzMjQ3NjI1IDAzNzYzMgAgMA==!@100" +
        "!dXN0YXIAMDByb290!@28!d2hlZWw=!@27!MDAwMDAwIAAwMDAwMDAgAGRpci9kZWVw.bG9uZwo=.."

internal const val GNU_SMALL: String =
    "ZGlyL2hlbGxvLnR4dA==!@87!MDAwMDY0NAAwMDAwMDAwADAwMDAwMDAAMDAwMDAwMDAwMDYAMTM2MDMyNDc2MjUAMDEyMzI" +
        "zACAw!@100!dXN0YXIgIAByb290!@28!d2hlZWw=.aGVsbG8K.ZGlyL2xpbms=!@92!MDAwMDc1NQAwMDAwMDAwADAwMDAwM" +
        "DAAMDAwMDAwMDAwMDAAMTM2MDMyNDc2MjUAMDEzMjAwACAyaGVsbG8udHh0!@91!dXN0YXIgIAByb290!@28!d2hlZWw=.."

internal const val GNU_LONG: String =
    "ZGlyL2RlZXAv!@91!MDAwMDc1NQAwMDAwMDAwADAwMDAwMDAAMDAwMDAwMDAwMDAAMTM2MDMyNDc2MjUAMDExNDAwACA1!@1" +
        "00!dXN0YXIgIAByb290!@28!d2hlZWw=.Li8uL0BMb25nTGluaw==!@87!MDAwMDAwMAAwMDAwMDAwADAwMDAwMDAAMDAwMD" +
        "AwMDAyMDYAMDAwMDAwMDAwMDAAMDExNzA0ACBM!@100!dXN0YXIgIAByb290!@28!d2hlZWw=.ZGlyL2RlZXAvbm5ubm5ubm" +
        "5ubm5ubm5ubm5ubm5ubm5ubm5ubm5ubm5ubm5ubm5ubm5ubm5ubm5ubm5ubm5ubm5ubm5ubm5ubm5ubm5ubm5ubm5ubm5ubm" +
        "5ubm5ubm5ubm5ubm5ubm5ubm5ubm5ubm5ubm5ubm5ubm5ubm5ubm5uLnR4dA==.ZGlyL2RlZXAvbm5ubm5ubm5ubm5ubm5ub" +
        "m5ubm5ubm5ubm5ubm5ubm5ubm5ubm5ubm5ubm5ubm5ubm5ubm5ubm5ubm5ubm5ubm5ubm5ubm5ubm5ubm5ubm5ubm5ubm5ub" +
        "m5ubjAwMDA2NDQAMDAwMDAwMAAwMDAwMDAwADAwMDAwMDAwMDA1ADEzNjAzMjQ3NjI1ADAzNTAyNwAgMA==!@100!dXN0YXI" +
        "gIAByb290!@28!d2hlZWw=.bG9uZwo=.."

internal const val GNU_LONG_LINK: String =
    "Li8uL0BMb25nTGluaw==!@87!MDAwMDAwMAAwMDAwMDAwADAwMDAwMDAAMDAwMDAwMDAxNTcAMDAwMDAwMDAwMDAAMDQwNDM" +
        "wACBLdHR0dHR0dHR0dHR0dHR0dHR0dHR0dHR0dHR0dHR0dHR0dHR0dHR0dHR0dHR0dHR0dHR0dHR0dHR0dHR0dHR0dHR0dHR" +
        "0dHR0dHR0dHR0dHR0dHR0dHR0dHR0dHR0dHR0dHR0dHVzdGFyICAAcm9vdA==!@28!d2hlZWw=.dHR0dHR0dHR0dHR0dHR0d" +
        "HR0dHR0dHR0dHR0dHR0dHR0dHR0dHR0dHR0dHR0dHR0dHR0dHR0dHR0dHR0dHR0dHR0dHR0dHR0dHR0dHR0dHR0dHR0dHR0d" +
        "HR0dHR0dHR0dHR0dHR0dHR0dHR0dHQ=.bG5r!@97!MDAwMDc1NQAwMDAwMDAwADAwMDAwMDAAMDAwMDAwMDAwMDAAMTM2MDM" +
        "yNDc2MjUAMDM3MTI3ACAydHR0dHR0dHR0dHR0dHR0dHR0dHR0dHR0dHR0dHR0dHR0dHR0dHR0dHR0dHR0dHR0dHR0dHR0dHR" +
        "0dHR0dHR0dHR0dHR0dHR0dHR0dHR0dHR0dHR0dHR0dHR0dHR0dHR0dHR0dHVzdGFyICAAcm9vdA==!@28!d2hlZWw=.."

internal const val PYTHON_GNU_BASE256: String =
    "YmlnLnR4dA==!@93!MDAwMDYwMACAAAAAACAAAIAAAAAAQAAAMDAwMDAwMDAwMTAA/////////////q6AMDEzMTExACAw!@1" +
        "00!dXN0YXIgIA==.YmFzZTI1Ngo=.................."

internal const val PYTHON_PAX_GLOBAL: String =
    "Li8uL0BQYXhIZWFkZXI=!@86!MDAwMDAwMAAwMDAwMDAwADAwMDAwMDAAMDAwMDAwMDAwNTQAMDAwMDAwMDAwMDAAMDEwMTc" +
        "zACBn!@100!dXN0YXIAMDA=.MTYgdW5hbWU9Z2xvYmFsCjkgZ2lkPTQyCjE5IGNvbW1lbnQ9aWdub3JlZAo=.YS50eHQ=!@9" +
        "5!MDAwMDY0NAAwMDAwMDAwADAwMDAwMDAAMDAwMDAwMDAwMDIAMTM3Mjc0MTAwMDAAMDA3NDczACAw!@100!dXN0YXIAMDBv" +
        "d24=.YQo=.Yi50eHQ=!@95!MDAwMDY0NAAwMDAwMDAwADAwMDAwMDAAMDAwMDAwMDAwMDIAMTM3Mjc0MTAwMDAAMDA2NzUwA" +
        "CAw!@100!dXN0YXIAMDA=.Ygo=.............."

internal const val PYTHON_PAX_UTF8: String =
    "Li8uL0BQYXhIZWFkZXI=!@86!MDAwMDAwMAAwMDAwMDAwADAwMDAwMDAAMDAwMDAwMDAwNTYAMDAwMDAwMDAwMDAAMDEwMjE" +
        "2ACB4!@100!dXN0YXIAMDA=.MjMgcGF0aD1ncsO8w59lL8OkLnR4dAoyMyBtdGltZT0xNjAwMDAwMDAwLjI1Cg==.Z3I/P2U" +
        "vPy50eHQ=!@89!MDAwMDY0NAAwMDAwMDAwADAwMDAwMDAAMDAwMDAwMDAwMDcAMTM3Mjc0MTAwMDAAMDA3NjY1ACAw!@100!" +
        "dXN0YXIAMDA=.dW1sYXV0Cg==................"

internal const val PYTHON_SPECIAL: String =
    "ZmlsZS50eHQ=!@92!MDAwMDY0NAAwMDAwMDAwADAwMDAwMDAAMDAwMDAwMDAwMDIAMDAwMDAwMDAwMDAAMDA3NDE1ACAw!@1" +
        "00!dXN0YXIAMDA=.eAo=.aGFyZA==!@96!MDAwMDY0NAAwMDAwMDAwADAwMDAwMDAAMDAwMDAwMDAwMDAAMDAwMDAwMDAwMD" +
        "AAMDEwMjUzACAxZmlsZS50eHQ=!@92!dXN0YXIAMDA=.Y2hy!@97!MDAwMDY0NAAwMDAwMDAwADAwMDAwMDAAMDAwMDAwMDA" +
        "wMDAAMDAwMDAwMDAwMDAAMDA3NzAxACAz!@100!dXN0YXIAMDA=!@64!MDAwMDAwMQAwMDAwMDAz.Ymxr!@97!MDAwMDY0NA" +
        "AwMDAwMDAwADAwMDAwMDAAMDAwMDAwMDAwMDAAMDAwMDAwMDAwMDAAMDA3NjczACA0!@100!dXN0YXIAMDA=!@64!MDAwMDA" +
        "xMAAwMDAwMDAw.Zmlmbw==!@96!MDAwMDY0NAAwMDAwMDAwADAwMDAwMDAAMDAwMDAwMDAwMDAAMDAwMDAwMDAwMDAAMDA2N" +
        "jA3ACA2!@100!dXN0YXIAMDA=.............."
