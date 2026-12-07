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

package managers.export

import com.gitb.xml.export.FileReference
import org.apache.commons.codec.binary.Base64
import org.apache.commons.io.FilenameUtils

import java.nio.charset.StandardCharsets
import java.nio.file.{Files, Path}
import java.util.Locale
import scala.collection.mutable

object ExportArchiveFiles {

  /** The name of the export's XML file (at the root of the archive). */
  final val EXPORT_XML_FILE_NAME = "export.xml"

  // Top-level folders of the archive's files.
  final val FOLDER_TEST_SUITES = "testSuites"
  final val FOLDER_RESOURCES_COMMUNITY = "resources/community"
  final val FOLDER_RESOURCES_SYSTEM = "resources/system"
  final val FOLDER_BADGES = "badges"
  final val FOLDER_THEMES = "themes"
  final val FOLDER_KEYSTORES = "keystores"
  final val FOLDER_PROPERTIES_DOMAIN = "properties/domain"
  final val FOLDER_PROPERTIES_ORGANISATION = "properties/organisation"
  final val FOLDER_PROPERTIES_SYSTEM = "properties/system"
  final val FOLDER_PROPERTIES_STATEMENT = "properties/statement"
  final val FOLDER_STYLESHEETS = "stylesheets"
  final val FOLDER_CONTENT_COMMUNITY = "content/community"
  final val FOLDER_CONTENT_SYSTEM = "content/system"
  final val FOLDER_TRANSLATIONS = "translations"

  private final val MAX_SEGMENT_LENGTH = 100
  private final val WINDOWS_RESERVED_NAMES = Set("con", "prn", "aux", "nul") ++ (1 to 9).flatMap(i => Set("com" + i, "lpt" + i))

  /**
   * Make a name usable as a single path segment of the archive (portable across file systems): only letters, digits,
   * spaces, '.', '_' and '-' are kept (others are replaced by '_'), leading dots and trailing dots/spaces are removed,
   * the length is capped and Windows reserved names are avoided.
   */
  def sanitiseSegment(name: String): String = {
    val value = Option(name).getOrElse("").map { c =>
      if (Character.isLetterOrDigit(c) || c == ' ' || c == '.' || c == '_' || c == '-') c else '_'
    }.dropWhile(_ == '.').reverse.dropWhile(c => c == '.' || c == ' ').reverse.trim
    var result = if (value.isEmpty) "_" else value
    if (result.length > MAX_SEGMENT_LENGTH) {
      // Keep the extension (if short) when truncating.
      val extension = FilenameUtils.getExtension(result)
      result = if (extension.nonEmpty && extension.length < 10) {
        result.substring(0, MAX_SEGMENT_LENGTH - extension.length - 1) + "." + extension
      } else {
        result.substring(0, MAX_SEGMENT_LENGTH)
      }
    }
    if (WINDOWS_RESERVED_NAMES.contains(FilenameUtils.getBaseName(result).toLowerCase(Locale.ROOT))) {
      result = "_" + result
    }
    result
  }

  /**
   * A file name made of a base name and a suffix (e.g. "_fr.html"), shortening the base name as needed so that the
   * suffix is not lost when the length is capped.
   */
  def nameWithSuffix(baseName: String, suffix: String): String = {
    baseName.take(MAX_SEGMENT_LENGTH - suffix.length) + suffix
  }

}

/**
 * The files of an export archive that are recorded as separate entries (instead of inline content in the export XML).
 *
 * Files are placed in a folder per category and named after the exported entities (to be readable and stable across
 * exports), made unique if needed by suffixing "_2", "_3", etc. Uniqueness is checked case-insensitively, given that
 * archives may be extracted on case-insensitive file systems. The returned references are paths relative to the root of
 * the archive (where the export XML is placed), always using '/' as separator.
 *
 * Not thread-safe: an instance is used by a single export.
 *
 * @param root The folder in which the archive's contents are prepared.
 */
class ExportArchiveFiles(val root: Path) {

  import ExportArchiveFiles._

  private val reserved = mutable.HashSet[String](key("", EXPORT_XML_FILE_NAME))
  private val folders = mutable.HashMap[Any, String]()

  private def reserve(parent: String, name: String): String = {
    val sanitised = sanitiseSegment(name)
    val baseName = FilenameUtils.getBaseName(sanitised)
    val extension = FilenameUtils.getExtension(sanitised)
    var candidate = sanitised
    var counter = 1
    while (reserved.contains(key(parent, candidate))) {
      counter += 1
      candidate = baseName + "_" + counter + (if (extension.isEmpty) "" else "." + extension)
    }
    reserved += key(parent, candidate)
    if (parent.isEmpty) candidate else parent + "/" + candidate
  }

  private def key(parent: String, name: String): String = {
    (parent + "/" + name).toLowerCase(Locale.ROOT)
  }

  /**
   * The (unique) folder for an entity, allocated on its first use.
   *
   * @param entityKey The key identifying the entity (the same folder is returned for the same key).
   * @param parent The parent folder.
   * @param name The preferred name of the folder.
   * @return The folder's relative path.
   */
  def folder(entityKey: Any, parent: String, name: String): String = {
    folders.getOrElseUpdate(entityKey, reserve(parent, name))
  }

  private def allocate(folder: String, name: String): (String, Path) = {
    val relativePath = reserve(folder, name)
    val path = root.resolve(relativePath)
    Files.createDirectories(path.getParent)
    (relativePath, path)
  }

  private def reference(relativePath: String, contentType: Option[String]): FileReference = {
    val ref = new FileReference
    ref.setValue(relativePath)
    contentType.foreach(ref.setContentType)
    ref
  }

  /**
   * Copy a file into the archive.
   */
  def copy(folder: String, name: String, source: Path, contentType: Option[String] = None): FileReference = {
    val (relativePath, target) = allocate(folder, name)
    Files.copy(source, target)
    reference(relativePath, contentType)
  }

  /**
   * Write a text (UTF-8) into the archive.
   */
  def text(folder: String, name: String, content: String): FileReference = {
    val (relativePath, target) = allocate(folder, name)
    Files.writeString(target, Option(content).getOrElse(""), StandardCharsets.UTF_8)
    reference(relativePath, None)
  }

  /**
   * Write a base64 value (possibly a data URL) into the archive as its decoded bytes.
   */
  def base64(folder: String, name: String, base64OrDataUrl: String): FileReference = {
    val base64 = if (base64OrDataUrl.startsWith("data:")) base64OrDataUrl.substring(base64OrDataUrl.indexOf(',') + 1) else base64OrDataUrl
    val (relativePath, target) = allocate(folder, name)
    Files.write(target, Base64.decodeBase64(base64))
    reference(relativePath, None)
  }

  /**
   * Allocate a target file in the archive to be written by the caller.
   *
   * @return The reference and the path to write to.
   */
  def target(folder: String, name: String): (FileReference, Path) = {
    val (relativePath, target) = allocate(folder, name)
    (reference(relativePath, None), target)
  }

}
