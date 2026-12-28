package com.example.core

import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Pure-Kotlin OOXML document generator producing valid, editable Word (`.docx`)
 * and PowerPoint (`.pptx`) files with zero external native dependencies.
 * Inspired by `python-docx` (MIT) and `python-pptx` (MIT).
 */
data class SlideDeckItem(
    val title: String,
    val bullets: List<String>,
    val speakerNote: String = "",
)

object OfficeDocumentGenerator {

    fun buildDocxBytes(
        title: String,
        bodyMarkdown: String,
        sources: List<String> = emptyList(),
    ): ByteArray {
        val bos = ByteArrayOutputStream()
        ZipOutputStream(bos).use { zos ->
            putXml(zos, "[Content_Types].xml", DOCX_CONTENT_TYPES)
            putXml(zos, "_rels/.rels", DOCX_ROOT_RELS)
            putXml(zos, "word/_rels/document.xml.rels", DOCX_DOC_RELS)
            putXml(zos, "word/styles.xml", DOCX_STYLES)
            putXml(zos, "word/document.xml", buildDocxDocumentXml(title, bodyMarkdown, sources))
        }
        return bos.toByteArray()
    }

    fun buildPptxBytes(
        deckTitle: String,
        slides: List<SlideDeckItem>,
    ): ByteArray {
        val safeSlides = if (slides.isEmpty()) {
            listOf(SlideDeckItem(title = deckTitle, bullets = listOf("Generado localmente con Enoc")))
        } else {
            slides.take(30)
        }
        val bos = ByteArrayOutputStream()
        ZipOutputStream(bos).use { zos ->
            putXml(zos, "[Content_Types].xml", buildPptxContentTypes(safeSlides.size))
            putXml(zos, "_rels/.rels", PPTX_ROOT_RELS)
            putXml(zos, "ppt/presentation.xml", buildPptxPresentationXml(safeSlides.size))
            putXml(zos, "ppt/_rels/presentation.xml.rels", buildPptxPresentationRels(safeSlides.size))
            putXml(zos, "ppt/theme/theme1.xml", PPTX_THEME_XML)
            putXml(zos, "ppt/slideMasters/slideMaster1.xml", PPTX_SLIDE_MASTER_XML)
            putXml(zos, "ppt/slideMasters/_rels/slideMaster1.xml.rels", PPTX_SLIDE_MASTER_RELS)
            putXml(zos, "ppt/slideLayouts/slideLayout1.xml", PPTX_SLIDE_LAYOUT_XML)
            putXml(zos, "ppt/slideLayouts/_rels/slideLayout1.xml.rels", PPTX_SLIDE_LAYOUT_RELS)

            safeSlides.forEachIndexed { idx, slide ->
                val num = idx + 1
                putXml(zos, "ppt/slides/slide$num.xml", buildPptxSlideXml(slide, num, safeSlides.size, deckTitle))
                putXml(zos, "ppt/slides/_rels/slide$num.xml.rels", PPTX_SLIDE_RELS)
            }
        }
        return bos.toByteArray()
    }

    private fun putXml(zos: ZipOutputStream, entryName: String, xml: String) {
        val entry = ZipEntry(entryName)
        zos.putNextEntry(entry)
        zos.write(xml.toByteArray(StandardCharsets.UTF_8))
        zos.closeEntry()
    }

    private fun escapeXml(raw: String): String = raw
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&apos;")
        .replace(Regex("[\\u0000-\\u0008\\u000B\\u000C\\u000E-\\u001F]"), "")

    private fun cleanMdInline(raw: String): String = raw
        .replace(Regex("""\*\*(.+?)\*\*"""), "$1")
        .replace(Regex("""__(.+?)__"""), "$1")
        .replace(Regex("""`([^`]+)`"""), "$1")
        .replace(Regex("""\*(.+?)\*"""), "$1")
        .trim()

    // ---- DOCX XML ----

    private fun buildDocxDocumentXml(
        title: String,
        bodyMarkdown: String,
        sources: List<String>,
    ): String = buildString {
        append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        append("""<w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"><w:body>""")

        // Title paragraph
        append(docxParagraph(cleanMdInline(title), bold = true, sizeHalfPts = 36, colorHex = "B8903B"))
        append(docxParagraph("Elaborado con Enoc", bold = false, sizeHalfPts = 18, colorHex = "64748B"))

        bodyMarkdown.lines().forEach { rawLine ->
            val line = rawLine.trimEnd()
            when {
                line.isBlank() -> append(docxParagraph("", sizeHalfPts = 12))
                line.startsWith("### ") ->
                    append(docxParagraph(cleanMdInline(line.removePrefix("### ")), bold = true, sizeHalfPts = 24, colorHex = "1E293B"))
                line.startsWith("## ") ->
                    append(docxParagraph(cleanMdInline(line.removePrefix("## ")), bold = true, sizeHalfPts = 28, colorHex = "0F172A"))
                line.startsWith("# ") ->
                    append(docxParagraph(cleanMdInline(line.removePrefix("# ")), bold = true, sizeHalfPts = 32, colorHex = "B8903B"))
                line.startsWith("- ") || line.startsWith("* ") ->
                    append(docxParagraph("• " + cleanMdInline(line.drop(2)), sizeHalfPts = 22))
                else ->
                    append(docxParagraph(cleanMdInline(line), sizeHalfPts = 22))
            }
        }

        if (sources.isNotEmpty()) {
            append(docxParagraph("", sizeHalfPts = 14))
            append(docxParagraph("Fuentes citadas", bold = true, sizeHalfPts = 24, colorHex = "B8903B"))
            sources.distinct().take(25).forEach { src ->
                append(docxParagraph("• ${cleanMdInline(src)}", sizeHalfPts = 20, colorHex = "475569"))
            }
        }

        append("""<w:sectPr><w:pgSz w:w="11906" w:h="16838"/><w:pgMar w:top="1440" w:right="1260" w:bottom="1440" w:left="1260"/></w:sectPr>""")
        append("""</w:body></w:document>""")
    }

    private fun docxParagraph(
        text: String,
        bold: Boolean = false,
        sizeHalfPts: Int = 22,
        colorHex: String = "0F172A",
    ): String {
        val escaped = escapeXml(text)
        val bTag = if (bold) "<w:b/>" else ""
        return """<w:p><w:r><w:rPr>$bTag<w:color w:val="$colorHex"/><w:sz w:val="$sizeHalfPts"/><w:szCs w:val="$sizeHalfPts"/></w:rPr><w:t xml:space="preserve">$escaped</w:t></w:r></w:p>"""
    }

    private const val DOCX_CONTENT_TYPES = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/>
  <Override PartName="/word/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.styles+xml"/>
</Types>"""

    private const val DOCX_ROOT_RELS = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/>
</Relationships>"""

    private const val DOCX_DOC_RELS = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>
</Relationships>"""

    private const val DOCX_STYLES = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<w:styles xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
  <w:docDefaults><w:rPrDefault><w:rPr><w:rFonts w:ascii="Calibri" w:hAnsi="Calibri"/><w:sz w:val="22"/></w:rPr></w:rPrDefault></w:docDefaults>
</w:styles>"""

    // ---- PPTX XML (16:9 Widescreen) ----

    private fun buildPptxContentTypes(slideCount: Int): String = buildString {
        append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        append("""<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">""")
        append("""<Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>""")
        append("""<Default Extension="xml" ContentType="application/xml"/>""")
        append("""<Override PartName="/ppt/presentation.xml" ContentType="application/vnd.openxmlformats-officedocument.presentationml.presentation.main+xml"/>""")
        append("""<Override PartName="/ppt/slideMasters/slideMaster1.xml" ContentType="application/vnd.openxmlformats-officedocument.presentationml.slideMaster+xml"/>""")
        append("""<Override PartName="/ppt/slideLayouts/slideLayout1.xml" ContentType="application/vnd.openxmlformats-officedocument.presentationml.slideLayout+xml"/>""")
        append("""<Override PartName="/ppt/theme/theme1.xml" ContentType="application/vnd.openxmlformats-officedocument.theme+xml"/>""")
        for (i in 1..slideCount) {
            append("""<Override PartName="/ppt/slides/slide$i.xml" ContentType="application/vnd.openxmlformats-officedocument.presentationml.slide+xml"/>""")
        }
        append("""</Types>""")
    }

    private fun buildPptxPresentationXml(slideCount: Int): String = buildString {
        append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        append("""<p:presentation xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships" xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main">""")
        append("""<p:sldMasterIdLst><p:sldMasterId id="2147483648" r:id="rId1"/></p:sldMasterIdLst>""")
        append("""<p:sldIdLst>""")
        for (i in 1..slideCount) {
            append("""<p:sldId id="${255 + i}" r:id="rId${i + 2}"/>""")
        }
        append("""</p:sldIdLst>""")
        append("""<p:sldSz cx="12192000" cy="6858000" type="screen16x9"/>""")
        append("""<p:notesSz cx="6858000" cy="9144000"/>""")
        append("""</p:presentation>""")
    }

    private fun buildPptxPresentationRels(slideCount: Int): String = buildString {
        append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        append("""<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""")
        append("""<Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/slideMaster" Target="slideMasters/slideMaster1.xml"/>""")
        append("""<Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/theme" Target="theme/theme1.xml"/>""")
        for (i in 1..slideCount) {
            append("""<Relationship Id="rId${i + 2}" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/slide" Target="slides/slide$i.xml"/>""")
        }
        append("""</Relationships>""")
    }

    private fun buildPptxSlideXml(
        slide: SlideDeckItem,
        index: Int,
        total: Int,
        deckTitle: String,
    ): String {
        val bulletsXml = buildString {
            slide.bullets.filter { it.isNotBlank() }.take(7).forEach { line ->
                append("""<a:p><a:pPr marL="180000" indent="0"/><a:r><a:rPr lang="es-ES" sz="2000" dirty="0"><a:solidFill><a:srgbClr val="E2E8F0"/></a:solidFill></a:rPr><a:t>• ${escapeXml(cleanMdInline(line))}</a:t></a:r></a:p>""")
            }
            if (slide.speakerNote.isNotBlank()) {
                append("""<a:p><a:r><a:rPr lang="es-ES" sz="1300" i="1" dirty="0"><a:solidFill><a:srgbClr val="94A3B8"/></a:solidFill></a:rPr><a:t>${escapeXml(cleanMdInline(slide.speakerNote.take(260)))}</a:t></a:r></a:p>""")
            }
        }
        val titleText = escapeXml(cleanMdInline(slide.title))
        val footerText = escapeXml("${deckTitle.take(40)}  ·  Diapositiva $index/$total  ·  Enoc")
        return """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<p:sld xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships" xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main">
  <p:cSld>
    <p:bg><p:bgPr><a:solidFill><a:srgbClr val="0F1419"/></a:solidFill><a:effectLst/></p:bgPr></p:bg>
    <p:spTree>
      <p:nvGrpSpPr><p:cNvPr id="1" name=""/><p:cNvGrpSpPr/><p:nvPr/></p:nvGrpSpPr>
      <p:grpSpPr><a:xfrm><a:off x="0" y="0"/><a:ext cx="0" cy="0"/><a:chOff x="0" y="0"/><a:chExt cx="0" cy="0"/></a:xfrm></p:grpSpPr>
      <p:sp>
        <p:nvSpPr><p:cNvPr id="2" name="Title"/><p:cNvSpPr/><p:nvPr/></p:nvSpPr>
        <p:spPr><a:xfrm><a:off x="720000" y="540000"/><a:ext cx="10752000" cy="1100000"/></a:xfrm><a:prstGeom prst="rect"><a:avLst/></a:prstGeom></p:spPr>
        <p:txBody><a:bodyPr wrap="square"/><a:lstStyle/>
          <a:p><a:r><a:rPr lang="es-ES" sz="3600" b="1" dirty="0"><a:solidFill><a:srgbClr val="D4AF5A"/></a:solidFill></a:rPr><a:t>$titleText</a:t></a:r></a:p>
        </p:txBody>
      </p:sp>
      <p:sp>
        <p:nvSpPr><p:cNvPr id="3" name="Body"/><p:cNvSpPr/><p:nvPr/></p:nvSpPr>
        <p:spPr><a:xfrm><a:off x="720000" y="1850000"/><a:ext cx="10752000" cy="4050000"/></a:xfrm><a:prstGeom prst="rect"><a:avLst/></a:prstGeom></p:spPr>
        <p:txBody><a:bodyPr wrap="square"/><a:lstStyle/>$bulletsXml</p:txBody>
      </p:sp>
      <p:sp>
        <p:nvSpPr><p:cNvPr id="4" name="Footer"/><p:cNvSpPr/><p:nvPr/></p:nvSpPr>
        <p:spPr><a:xfrm><a:off x="720000" y="6180000"/><a:ext cx="10752000" cy="420000"/></a:xfrm><a:prstGeom prst="rect"><a:avLst/></a:prstGeom></p:spPr>
        <p:txBody><a:bodyPr/><a:lstStyle/>
          <a:p><a:r><a:rPr lang="es-ES" sz="1200" dirty="0"><a:solidFill><a:srgbClr val="64748B"/></a:solidFill></a:rPr><a:t>$footerText</a:t></a:r></a:p>
        </p:txBody>
      </p:sp>
    </p:spTree>
  </p:cSld>
  <p:clrMapOvr><a:masterClrMapping/></p:clrMapOvr>
</p:sld>"""
    }

    private const val PPTX_ROOT_RELS = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="ppt/presentation.xml"/>
</Relationships>"""

    private const val PPTX_SLIDE_RELS = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/slideLayout" Target="../slideLayouts/slideLayout1.xml"/>
</Relationships>"""

    private const val PPTX_SLIDE_MASTER_RELS = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/slideLayout" Target="../slideLayouts/slideLayout1.xml"/>
  <Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/theme" Target="../theme/theme1.xml"/>
</Relationships>"""

    private const val PPTX_SLIDE_LAYOUT_RELS = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/slideMaster" Target="../slideMasters/slideMaster1.xml"/>
</Relationships>"""

    private const val PPTX_SLIDE_MASTER_XML = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<p:sldMaster xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships" xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main">
  <p:cSld><p:spTree><p:nvGrpSpPr><p:cNvPr id="1" name=""/><p:cNvGrpSpPr/><p:nvPr/></p:nvGrpSpPr><p:grpSpPr/></p:spTree></p:cSld>
  <p:clrMap bg1="lt1" tx1="dk1" bg2="lt2" tx2="dk2" accent1="accent1" accent2="accent2" accent3="accent3" accent4="accent4" accent5="accent5" accent6="accent6" hlink="hlink" folHlink="folHlink"/>
  <p:sldLayoutIdLst><p:sldLayoutId id="2147483649" r:id="rId1"/></p:sldLayoutIdLst>
</p:sldMaster>"""

    private const val PPTX_SLIDE_LAYOUT_XML = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<p:sldLayout xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships" xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main" type="blank" preserve="1">
  <p:cSld name="Blank"><p:spTree><p:nvGrpSpPr><p:cNvPr id="1" name=""/><p:cNvGrpSpPr/><p:nvPr/></p:nvGrpSpPr><p:grpSpPr/></p:spTree></p:cSld>
  <p:clrMapOvr><a:masterClrMapping/></p:clrMapOvr>
</p:sldLayout>"""

    private const val PPTX_THEME_XML = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<a:theme xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" name="EnocDarkGold">
  <a:themeElements>
    <a:clrScheme name="Enoc">
      <a:dk1><a:srgbClr val="0F1419"/></a:dk1><a:lt1><a:srgbClr val="F8FAFC"/></a:lt1>
      <a:dk2><a:srgbClr val="1E293B"/></a:dk2><a:lt2><a:srgbClr val="CBD5E1"/></a:lt2>
      <a:accent1><a:srgbClr val="D4AF5A"/></a:accent1><a:accent2><a:srgbClr val="94A3B8"/></a:accent2>
      <a:accent3><a:srgbClr val="10B981"/></a:accent3><a:accent4><a:srgbClr val="38BDF8"/></a:accent4>
      <a:accent5><a:srgbClr val="A78BFA"/></a:accent5><a:accent6><a:srgbClr val="F59E0B"/></a:accent6>
      <a:hlink><a:srgbClr val="D4AF5A"/></a:hlink><a:folHlink><a:srgbClr val="94A3B8"/></a:folHlink>
    </a:clrScheme>
    <a:fontScheme name="EnocFont"><a:majorFont><a:latin typeface="Calibri"/></a:majorFont><a:minorFont><a:latin typeface="Calibri"/></a:minorFont></a:fontScheme>
    <a:fmtScheme name="EnocFmt"><a:fillStyleLst><a:solidFill><a:schemeClr val="phClr"/></a:solidFill></a:fillStyleLst><a:lnStyleLst><a:ln w="9525"><a:solidFill><a:schemeClr val="phClr"/></a:solidFill></a:ln></a:lnStyleLst><a:effectStyleLst><a:effectStyle><a:effectLst/></a:effectStyle></a:effectStyleLst><a:bgFillStyleLst><a:solidFill><a:schemeClr val="phClr"/></a:solidFill></a:bgFillStyleLst></a:fmtScheme>
  </a:themeElements>
</a:theme>"""
}
