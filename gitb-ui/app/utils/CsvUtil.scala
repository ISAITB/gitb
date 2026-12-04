/*
 * Copyright (C) 2026 European Union
 *
 * Licensed under the EUPL, Version 1.2 or - as soon they will be approved by the European Commission - subsequent
 * versions of the EUPL (the "Licence"); You may not use this work except in compliance with the Licence.
 *
 * You may obtain a copy of the Licence at:
 *
 * https://interoperable-europe.ec.europa.eu/collection/eupl/eupl-text-eupl-12
 *
 * Unless required by applicable law or agreed to in writing, software distributed under the Licence is distributed on an
 * "AS IS" basis, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the Licence for
 * the specific language governing permissions and limitations under the Licence.
 */

package utils

import models.Constants
import play.api.mvc.RequestHeader

import java.io.Writer
import java.nio.charset.StandardCharsets
import java.nio.file.{Files, Path}

/**
 * Generation of CSV content (RFC 4180) for exports.
 */
object CsvUtil {

  val CSV_CONTENT_TYPE = "text/csv; charset=utf-8"

  // Encoded in UTF-8 as the byte order mark (EF BB BF).
  private val Bom: Char = 0xFEFF.toChar
  private val LineEnd = "\r\n"
  // Leading characters that make spreadsheet applications interpret a cell as a formula.
  private val FormulaPrefixes = Set('=', '+', '-', '@', '\t', '\r')

  /**
   * Whether the request asks for a CSV response (via its Accept header).
   */
  def wantsCsv(request: RequestHeader): Boolean = {
    request.headers.get(Constants.AcceptHeader).exists(_.toLowerCase.contains(Constants.MimeTypeCSV))
  }

  /**
   * A single CSV field: values that could be interpreted as formulas are prefixed with an apostrophe, and values
   * containing separators, quotes or line breaks are quoted (with quotes doubled).
   */
  def field(value: Option[String]): String = {
    value match {
      case Some(text) if text.nonEmpty =>
        val guarded = if (FormulaPrefixes.contains(text.charAt(0))) "'" + text else text
        if (guarded.exists(c => c == ',' || c == '"' || c == '\r' || c == '\n')) {
          "\"" + guarded.replace("\"", "\"\"") + "\""
        } else {
          guarded
        }
      case _ => ""
    }
  }

  /**
   * Open a CSV document file (UTF-8 with a byte order mark, so that spreadsheet applications detect the encoding)
   * starting with the provided header. Rows are then written one by one (the document is never held in memory).
   */
  def open(file: Path, headers: Seq[String]): CsvFileWriter = {
    val writer = new CsvFileWriter(Files.newBufferedWriter(file, StandardCharsets.UTF_8))
    try {
      writer.writeBom()
      writer.writeLine(headers.map(Some(_)))
      writer
    } catch {
      case e: Exception =>
        writer.close()
        throw e
    }
  }

  class CsvFileWriter private[CsvUtil] (writer: Writer) extends AutoCloseable {

    private[CsvUtil] def writeBom(): Unit = writer.write(Bom)

    def writeLine(values: Seq[Option[String]]): Unit = {
      var first = true
      values.foreach { value =>
        if (!first) writer.write(',')
        writer.write(field(value))
        first = false
      }
      writer.write(LineEnd)
    }

    override def close(): Unit = writer.close()

  }

}
