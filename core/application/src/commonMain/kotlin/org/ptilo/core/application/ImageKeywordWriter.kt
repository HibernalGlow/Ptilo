package org.ptilo.core.application

/** Writes Shaft-compatible XMP keywords to downloaded JPEG files on a best-effort basis. */
internal expect suspend fun writeImageKeywords(path: String, tags: List<String>): Boolean

internal fun buildKeywordSegment(tags: List<String>): ByteArray? {
    val keywords = tags.map { it.trim() }.filter { it.isNotEmpty() }
    if (keywords.isEmpty()) return null
    val items = keywords.joinToString("") { tag ->
        val escaped = tag.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
            .replace("\"", "&quot;").replace("'", "&apos;")
        "     <rdf:li>$escaped</rdf:li>\n"
    }
    val packet = "<?xpacket begin=\"\uFEFF\" id=\"W5M0MpCehiHzreSzNTczkc9d\"?>\n" +
        "<x:xmpmeta xmlns:x=\"adobe:ns:meta/\">\n" +
        " <rdf:RDF xmlns:rdf=\"http://www.w3.org/1999/02/22-rdf-syntax-ns#\">\n" +
        "  <rdf:Description rdf:about=\"\" xmlns:dc=\"http://purl.org/dc/elements/1.1/\">\n" +
        "   <dc:subject>\n    <rdf:Bag>\n" + items +
        "    </rdf:Bag>\n   </dc:subject>\n  </rdf:Description>\n </rdf:RDF>\n" +
        "</x:xmpmeta>\n<?xpacket end=\"w\"?>"
    val signature = "http://ns.adobe.com/xap/1.0/\u0000".encodeToByteArray()
    val content = packet.encodeToByteArray()
    val length = 2 + signature.size + content.size
    if (length > 0xffff) return null
    return byteArrayOf(0xff.toByte(), 0xe1.toByte(), (length shr 8).toByte(), length.toByte()) + signature + content
}
