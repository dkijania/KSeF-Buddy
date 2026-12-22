/*
 * Copyright KG Soft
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

package com.kgurgul.openksef.domain.pdf

// Zmodyfikowano na potrzeby KSeF Buddy (2026). Zob. NOTICE.

/**
 * A single element of a parsed XML tree. Namespace prefixes are stripped from element and attribute
 * names because KSeF FA documents use a single default namespace.
 */
internal class XmlNode(
    val name: String,
    val attributes: Map<String, String>,
    val children: List<XmlNode>,
    val text: String,
) {
    fun child(name: String): XmlNode? = children.firstOrNull { it.name == name }

    fun children(name: String): List<XmlNode> = children.filter { it.name == name }

    fun childText(name: String): String? = child(name)?.text?.takeIf { it.isNotEmpty() }
}

/**
 * A minimal, dependency-free XML reader sufficient for the well-formed, machine-generated XML that
 * KSeF returns. It is intentionally lenient (it does not validate close-tag names) and supports the
 * subset of XML found in FA invoices: elements, attributes, text, CDATA, comments and the standard
 * five entities plus numeric character references.
 */
internal object MiniXml {

    fun parse(input: String): XmlNode =
        Parser(input, strict = false, maxDepth = Int.MAX_VALUE).parseDocument()

    /**
     * KSeF Buddy: tryb ścisły dla dokumentów, z których liczymy terminy płatności. Odrzuca DTD i
     * deklaracje encji (bez odwołań do zasobów zewnętrznych), sprawdza nazwy znaczników
     * zamykających, niedomknięte komentarze i CDATA oraz ogranicza głębokość zagnieżdżenia. Czas
     * parsowania jest liniowy względem rozmiaru wejścia, a rozmiar ogranicza wywołujący.
     *
     * @throws IllegalStateException dla dokumentu niepoprawnego albo przekraczającego limity
     */
    fun parseStrict(input: String, maxDepth: Int): XmlNode =
        Parser(input, strict = true, maxDepth = maxDepth).parseDocument()

    private class Parser(
        private val s: String,
        private val strict: Boolean,
        private val maxDepth: Int,
    ) {
        private var i = 0

        fun parseDocument(): XmlNode {
            skipMisc()
            val root = parseElement(depth = 1)
            if (strict) {
                skipMisc()
                if (i < s.length) error("Unexpected content after the root element")
            }
            return root
        }

        private fun skipMisc() {
            while (i < s.length) {
                skipWhitespace()
                when {
                    i >= s.length -> return
                    startsWith("<?") -> skipUntil("?>")
                    startsWith("<!--") -> skipUntil("-->")
                    startsWith("<!") -> {
                        if (strict) error("DTD and entity declarations are not supported")
                        skipUntil(">")
                    }
                    else -> return
                }
            }
        }

        private fun parseElement(depth: Int): XmlNode {
            if (depth > maxDepth) error("XML nesting is deeper than $maxDepth")
            expect('<')
            val rawName = readName()
            val attrs = parseAttributes()
            skipWhitespace()
            if (startsWith("/>")) {
                i += 2
                return XmlNode(localName(rawName), attrs, emptyList(), "")
            }
            expect('>')

            val children = ArrayList<XmlNode>()
            val text = StringBuilder()
            while (true) {
                if (i >= s.length) error("Unexpected end of XML while reading <$rawName>")
                when {
                    startsWith("</") -> {
                        i += 2
                        val closing = readName()
                        if (strict && closing != rawName) {
                            error("Closing tag </$closing> does not match <$rawName>")
                        }
                        skipWhitespace()
                        expect('>')
                        break
                    }
                    startsWith("<!--") -> skipUntil("-->")
                    startsWith("<![CDATA[") -> {
                        i += 9
                        val end = s.indexOf("]]>", i)
                        if (strict && end == -1) error("Unterminated CDATA section")
                        val stop = if (end == -1) s.length else end
                        text.append(s, i, stop)
                        i = if (end == -1) s.length else end + 3
                    }
                    startsWith("<?") -> skipUntil("?>")
                    strict && startsWith("<!") -> error("Unexpected declaration in element")
                    s[i] == '<' -> children.add(parseElement(depth + 1))
                    else -> {
                        val start = i
                        while (i < s.length && s[i] != '<') i++
                        text.append(decodeEntities(s.substring(start, i)))
                    }
                }
            }
            return XmlNode(localName(rawName), attrs, children, text.toString().trim())
        }

        private fun parseAttributes(): Map<String, String> {
            val map = LinkedHashMap<String, String>()
            while (true) {
                skipWhitespace()
                if (i >= s.length) break
                val c = s[i]
                if (c == '>' || c == '/' || c == '?') break
                val name = readName()
                skipWhitespace()
                if (i < s.length && s[i] == '=') {
                    i++
                    skipWhitespace()
                    if (i >= s.length) break
                    val quote = s[i]
                    i++
                    val start = i
                    while (i < s.length && s[i] != quote) i++
                    map[localName(name)] = decodeEntities(s.substring(start, i))
                    if (i < s.length) i++ // consume closing quote
                } else {
                    map[localName(name)] = ""
                }
            }
            return map
        }

        private fun readName(): String {
            val start = i
            while (i < s.length) {
                val c = s[i]
                if (c.isWhitespace() || c == '>' || c == '/' || c == '=' || c == '?') break
                i++
            }
            return s.substring(start, i)
        }

        private fun localName(name: String): String {
            val idx = name.indexOf(':')
            return if (idx >= 0) name.substring(idx + 1) else name
        }

        private fun skipWhitespace() {
            while (i < s.length && s[i].isWhitespace()) i++
        }

        private fun startsWith(prefix: String): Boolean = s.startsWith(prefix, i)

        private fun skipUntil(marker: String) {
            val idx = s.indexOf(marker, i)
            if (strict && idx == -1) error("Unterminated '$marker'")
            i = if (idx == -1) s.length else idx + marker.length
        }

        private fun expect(c: Char) {
            if (i >= s.length || s[i] != c) error("Expected '$c' at position $i")
            i++
        }
    }

    private fun decodeEntities(raw: String): String {
        if (!raw.contains('&')) return raw
        val sb = StringBuilder(raw.length)
        var idx = 0
        while (idx < raw.length) {
            val c = raw[idx]
            if (c != '&') {
                sb.append(c)
                idx++
                continue
            }
            val semi = raw.indexOf(';', idx)
            val entity = if (semi == -1) null else raw.substring(idx + 1, semi)
            val decoded =
                when {
                    entity == null -> null
                    entity == "amp" -> "&"
                    entity == "lt" -> "<"
                    entity == "gt" -> ">"
                    entity == "quot" -> "\""
                    entity == "apos" -> "'"
                    entity.startsWith("#x") || entity.startsWith("#X") ->
                        entity.substring(2).toIntOrNull(16)?.let(::codePointToString)
                    entity.startsWith("#") ->
                        entity.substring(1).toIntOrNull()?.let(::codePointToString)
                    else -> null
                }
            if (decoded != null) {
                sb.append(decoded)
                idx = semi + 1
            } else {
                sb.append(c)
                idx++
            }
        }
        return sb.toString()
    }

    private fun codePointToString(codePoint: Int): String =
        if (codePoint in 0..0xFFFF) {
            codePoint.toChar().toString()
        } else {
            val v = codePoint - 0x10000
            charArrayOf((0xD800 + (v shr 10)).toChar(), (0xDC00 + (v and 0x3FF)).toChar())
                .concatToString()
        }
}
