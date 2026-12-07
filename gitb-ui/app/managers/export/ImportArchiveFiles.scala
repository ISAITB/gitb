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

import com.gitb.utils.XMLUtils
import com.gitb.xml.export._
import jakarta.xml.bind.{JAXBContext, Unmarshaller}
import managers.TranslationOverrideManager

import java.nio.charset.StandardCharsets
import java.nio.file.{Files, Path}
import scala.collection.mutable.ListBuffer
import scala.util.Using

/**
 * Raised when a file reference of an export XML is invalid (unsafe or not pointing to a file of the archive).
 *
 * @param reference The reference as found in the XML.
 */
class InvalidFileReferenceException(val reference: String, message: String) extends IllegalStateException(message)

/**
 * Reading of an export XML and resolution of its references to the other files of its (extracted) archive.
 *
 * The export XML is untrusted content: a reference is accepted only if it is a relative path that, once resolved
 * against the folder of the XML file (following any symbolic links), points to an existing regular file within that
 * folder.
 */
object ImportArchiveFiles {

  private lazy val jaxbContext = JAXBContext.newInstance(classOf[Export])

  /**
   * The elements of an export XML that refer to files of the archive, collected while reading it.
   */
  private class References extends Unmarshaller.Listener {

    val fileReferences: ListBuffer[FileReference] = ListBuffer()
    val fieldTranslations: ListBuffer[FieldTranslation] = ListBuffer()
    val richContents: ListBuffer[RichCommunityContent] = ListBuffer()
    val translationOverrides: ListBuffer[TranslationOverride] = ListBuffer()

    override def afterUnmarshal(target: Any, parent: Any): Unit = {
      target match {
        case reference: FileReference => fileReferences += reference
        case translation: FieldTranslation if translation.getFile != null => fieldTranslations += translation
        case content: RichCommunityContent if content.getContentFile != null => richContents += content
        case translationOverride: TranslationOverride if translationOverride.getContentFile != null || translationOverride.getBaselineFile != null => translationOverrides += translationOverride
        case _ =>
      }
    }
  }

  /**
   * Read an export XML file and prepare its data for its processing:
   * - Every file reference is checked to be valid (so that an invalid archive fails before anything is imported).
   * - The references of texts (rich content, translations and translation overrides) are replaced by the referenced
   *   texts, given that these are processed as texts (translated, stored in the database). The same applies to the
   *   baselines of translation overrides.
   *
   * @param xmlFile The export XML file (at the root of the extracted archive).
   * @return The data.
   * @throws InvalidFileReferenceException If a reference is not valid.
   */
  def read(xmlFile: Path): Export = {
    val references = new References
    val data = Using.resource(Files.newInputStream(xmlFile)) { stream =>
      val unmarshaller = jaxbContext.createUnmarshaller()
      unmarshaller.setListener(references)
      // Secure reading of the XML (no DTDs or external entities), as for XMLUtils.unmarshal.
      val reader = XMLUtils.getSecureXMLInputFactory.createXMLStreamReader(stream)
      try {
        unmarshaller.unmarshal(reader, classOf[Export]).getValue
      } finally {
        reader.close()
      }
    }
    val xmlFolder = xmlFile.getParent
    references.fileReferences.foreach(resolve(xmlFolder, _))
    references.richContents.foreach { content =>
      content.setContent(readText(xmlFolder, content.getContentFile))
      content.setContentFile(null)
    }
    references.translationOverrides.foreach { translationOverride =>
      if (translationOverride.getContentFile != null) {
        translationOverride.setContent(readText(xmlFolder, translationOverride.getContentFile))
        translationOverride.setContentFile(null)
      }
      if (translationOverride.getBaselineFile != null) {
        translationOverride.setBaseline(readBaseline(xmlFolder, translationOverride.getBaselineFile))
        translationOverride.setBaselineFile(null)
      }
    }
    references.fieldTranslations.foreach { translation =>
      translation.setValue(readText(xmlFolder, translation.getFile))
      translation.setFile(null)
    }
    data
  }

  private def readBaseline(xmlFolder: Path, reference: FileReference): TranslationBaseline = {
    val entries = TranslationOverrideManager.readBaseline(readText(xmlFolder, reference)).getOrElse {
      throw new InvalidFileReferenceException(reference.getValue, "Invalid file reference [" + reference.getValue + "]: not a JSON object of texts")
    }
    val baseline = new TranslationBaseline
    entries.toList.sortBy(_._1).foreach { case (key, value) =>
      val entry = new TranslationBaselineEntry
      entry.setKey(key)
      entry.setValue(value)
      baseline.getEntry.add(entry)
    }
    baseline
  }

  private def readText(xmlFolder: Path, reference: FileReference): String = {
    Files.readString(resolve(xmlFolder, reference), StandardCharsets.UTF_8)
  }

  private def readText(xmlFolder: Path, reference: String): String = {
    Files.readString(resolve(xmlFolder, reference), StandardCharsets.UTF_8)
  }

  /**
   * Resolve a reference to the path of the referenced file.
   *
   * @param xmlFolder The folder of the export XML file (the root of the extracted archive).
   * @param reference The reference.
   * @return The referenced file's path.
   * @throws InvalidFileReferenceException If the reference is not valid.
   */
  def resolve(xmlFolder: Path, reference: FileReference): Path = {
    resolve(xmlFolder, Option(reference).map(_.getValue).orNull)
  }

  /**
   * Resolve a reference (relative path) to the path of the referenced file.
   *
   * @param xmlFolder The folder of the export XML file (the root of the extracted archive).
   * @param reference The relative path.
   * @return The referenced file's path.
   * @throws InvalidFileReferenceException If the reference is not valid.
   */
  def resolve(xmlFolder: Path, reference: String): Path = {
    val value = Option(reference).map(_.trim).getOrElse("")
    def invalid(reason: String) = new InvalidFileReferenceException(value, "Invalid file reference [" + value + "]: " + reason)
    if (value.isEmpty) {
      throw invalid("no path is defined")
    }
    val normalisedValue = value.replace('\\', '/')
    if (normalisedValue.startsWith("/") || normalisedValue.contains(":")) {
      throw invalid("absolute paths are not allowed")
    }
    if (normalisedValue.split('/').contains("..")) {
      throw invalid("parent folder references are not allowed")
    }
    val root = xmlFolder.toRealPath()
    val target = root.resolve(normalisedValue).normalize()
    if (!target.startsWith(root) || !Files.isRegularFile(target)) {
      throw invalid("no such file in the archive")
    }
    val realTarget = target.toRealPath()
    if (!realTarget.startsWith(root)) {
      throw invalid("the file is outside the archive")
    }
    realTarget
  }

}
