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

import models.Enums.{ImportItemChoice, ImportItemMatch, ImportItemType}

import scala.collection.mutable

object SandboxImportOptions {

  val EnvCreate = "DATA_ARCHIVE_CREATE"
  val EnvUpdate = "DATA_ARCHIVE_UPDATE"
  val EnvDelete = "DATA_ARCHIVE_DELETE"
  val EnvExclude = "DATA_ARCHIVE_EXCLUDE"
  val EnvCreateExclude = "DATA_ARCHIVE_CREATE_EXCLUDE"
  val EnvUpdateExclude = "DATA_ARCHIVE_UPDATE_EXCLUDE"
  val EnvDeleteExclude = "DATA_ARCHIVE_DELETE_EXCLUDE"
  val EnvKeepPasswords = "DATA_ARCHIVE_KEEP_PASSWORDS"

  // Everything is created, updated and deleted to match the archive.
  val default: SandboxImportOptions = SandboxImportOptions()

  /**
   * The name with which an item type is referred to in the exclusion lists.
   */
  def typeName(itemType: ImportItemType.Value): String = {
    val name = itemType.toString
    s"${name.head.toLower}${name.tail}"
  }

  /**
   * Parse the options from the provided (environment) variables. Any value that cannot be understood results in an
   * error, as ignoring it could mean applying changes (e.g. deletions) that were meant to be prevented.
   *
   * @return The errors or the parsed options.
   */
  def parse(variable: String => Option[String]): Either[List[String], SandboxImportOptions] = {
    val errors = mutable.ListBuffer[String]()
    def valueOf(name: String): Option[String] = variable(name).map(_.trim).filter(_.nonEmpty)
    def flag(name: String, defaultValue: Boolean): Boolean = {
      valueOf(name).map(_.toLowerCase) match {
        case None => defaultValue
        case Some("true") => true
        case Some("false") => false
        case Some(other) =>
          errors += s"Invalid value [$other] for $name (expected true or false)."
          defaultValue
      }
    }
    lazy val typesByName = ImportItemType.values.toList.map(itemType => typeName(itemType).toLowerCase -> itemType).toMap
    def types(name: String): Set[ImportItemType.Value] = {
      valueOf(name).map(_.split(',').toList.map(_.trim).filter(_.nonEmpty)).getOrElse(List.empty).flatMap { value =>
        val itemType = typesByName.get(value.toLowerCase)
        if (itemType.isEmpty) {
          errors += s"Unknown item type [$value] in $name (expected one of: ${ImportItemType.values.toList.map(typeName).mkString(", ")})."
        }
        itemType
      }.toSet
    }
    val excludedFromAll = types(EnvExclude)
    val options = SandboxImportOptions(
      createNew = flag(EnvCreate, defaultValue = true),
      updateMatching = flag(EnvUpdate, defaultValue = true),
      deleteUnmatched = flag(EnvDelete, defaultValue = true),
      createExclusions = types(EnvCreateExclude) ++ excludedFromAll,
      updateExclusions = types(EnvUpdateExclude) ++ excludedFromAll,
      deleteExclusions = types(EnvDeleteExclude) ++ excludedFromAll,
      keepPasswords = flag(EnvKeepPasswords, defaultValue = false)
    )
    if (errors.isEmpty) {
      Right(options)
    } else {
      Left(errors.toList)
    }
  }

}

/**
 * How a data archive is to be applied when there is no user to review its import preview.
 */
case class SandboxImportOptions(createNew: Boolean = true,
                                updateMatching: Boolean = true,
                                deleteUnmatched: Boolean = true,
                                createExclusions: Set[ImportItemType.Value] = Set.empty,
                                updateExclusions: Set[ImportItemType.Value] = Set.empty,
                                deleteExclusions: Set[ImportItemType.Value] = Set.empty,
                                keepPasswords: Boolean = false) {

  /**
   * Set the choice of all import items (and their children) that do not have one already.
   *
   * @param items The items of the import preview.
   * @param deletionsArchive Whether this is an archive of deletions. Deleting is then the archive's purpose, so only the
   *                         exclusions apply.
   */
  def approve(items: Iterable[ImportItem], deletionsArchive: Boolean = false): Unit = {
    items.foreach { item =>
      if (item.itemChoice.isEmpty) {
        item.itemMatch match {
          case ImportItemMatch.ArchiveOnly =>
            if (createNew && !createExclusions.contains(item.itemType)) {
              item.itemChoice = Some(ImportItemChoice.Proceed)
            } else {
              item.itemChoice = Some(ImportItemChoice.Skip)
              // Whatever is contained in this cannot be processed.
              setForDescendants(item, ImportItemChoice.SkipDueToParent)
            }
          case ImportItemMatch.Both =>
            if (item.itemType == ImportItemType.Settings && isFullyExcluded(item.itemType)) {
              // The system settings are only a container: excluding them means excluding all that they contain.
              item.itemChoice = Some(ImportItemChoice.Skip)
              setForDescendants(item, ImportItemChoice.SkipDueToParent)
            } else if (updateMatching && !updateExclusions.contains(item.itemType)) {
              item.itemChoice = Some(ImportItemChoice.Proceed)
            } else if (item.childrenItems.nonEmpty) {
              item.itemChoice = Some(ImportItemChoice.SkipProcessChildren)
            } else {
              item.itemChoice = Some(ImportItemChoice.Skip)
            }
          case _ => // Only in the DB.
            if ((deletionsArchive || deleteUnmatched) && !deleteExclusions.contains(item.itemType)) {
              item.itemChoice = Some(ImportItemChoice.Proceed)
            } else {
              item.itemChoice = Some(ImportItemChoice.Skip)
              // Keeping an item means keeping all that it contains.
              setForDescendants(item, ImportItemChoice.Skip)
            }
        }
      }
      approve(item.childrenItems, deletionsArchive)
    }
  }

  /**
   * A text listing, per item type, the number of items to create, update, delete and skip.
   */
  def summarise(items: Iterable[ImportItem]): String = {
    val counts = mutable.Map[ImportItemType.Value, mutable.Map[String, Int]]()
    def count(item: ImportItem): Unit = {
      if (item.itemType != ImportItemType.Settings) {
        val action = if (!item.itemChoice.contains(ImportItemChoice.Proceed)) {
          "skip"
        } else {
          item.itemMatch match {
            case ImportItemMatch.ArchiveOnly => "create"
            case ImportItemMatch.Both => "update"
            case _ => "delete"
          }
        }
        val typeCounts = counts.getOrElseUpdate(item.itemType, mutable.Map[String, Int]())
        typeCounts.update(action, typeCounts.getOrElse(action, 0) + 1)
      }
      item.childrenItems.foreach(count)
    }
    items.foreach(count)
    counts.toList.sortBy(_._1.id).map { case (itemType, typeCounts) =>
      val actions = List("create", "update", "delete", "skip").flatMap(action => typeCounts.get(action).map(total => s"$action $total"))
      s"${SandboxImportOptions.typeName(itemType)} (${actions.mkString(", ")})"
    }.mkString(", ")
  }

  def describe(): String = {
    def exclusions(types: Set[ImportItemType.Value]): String = types.toList.sortBy(_.id).map(SandboxImportOptions.typeName).mkString("[", ", ", "]")
    s"create new data: $createNew (excluding ${exclusions(createExclusions)}), update matching data: $updateMatching (excluding ${exclusions(updateExclusions)}), " +
      s"delete unmatched data: $deleteUnmatched (excluding ${exclusions(deleteExclusions)}), keep existing passwords: $keepPasswords"
  }

  private def isFullyExcluded(itemType: ImportItemType.Value): Boolean = {
    createExclusions.contains(itemType) && updateExclusions.contains(itemType) && deleteExclusions.contains(itemType)
  }

  private def setForDescendants(item: ImportItem, choice: ImportItemChoice.Value): Unit = {
    item.childrenItems.foreach { child =>
      child.itemChoice = Some(choice)
      setForDescendants(child, choice)
    }
  }

}
