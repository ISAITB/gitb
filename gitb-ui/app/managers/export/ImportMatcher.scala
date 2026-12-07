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

import scala.collection.mutable

/**
 * The pairing of an archive's entries with the existing ones.
 *
 * @param matched The existing entry of each paired archive entry (keyed by the archive entry's ID).
 * @param unmatched The existing entries not paired with any archive entry.
 */
case class ImportMatches[T](matched: Map[String, T], unmatched: List[T])

/**
 * Pairs the entries of an import archive with the existing entries (of the same parent) that they correspond to.
 *
 * Entries are paired by API key first, given that this identifies an entry even if it was renamed or if other entries
 * have the same name. All API keys are considered before any name, so that a name can never take an entry that another
 * archive entry identifies by its API key. The remaining entries are paired by name, each existing entry being used
 * once (existing entries with the same name are used in the order of their IDs).
 */
object ImportMatcher {

  /**
   * @param archiveEntries The archive's entries.
   * @param existingEntries The existing entries.
   * @param archiveId The ID of an archive entry (within the archive).
   * @param archiveApiKey The API key of an archive entry (if any).
   * @param archiveName The name by which to pair an archive entry, or none if it cannot be paired by name.
   * @param existingId The ID of an existing entry.
   * @param existingApiKey The API key of an existing entry (if any).
   * @param existingName The name of an existing entry.
   */
  def pair[A, T](archiveEntries: Iterable[A], existingEntries: Iterable[T])
                (archiveId: A => String, archiveApiKey: A => Option[String], archiveName: A => Option[String])
                (existingId: T => Long, existingApiKey: T => Option[String], existingName: T => String): ImportMatches[T] = {
    val archive = archiveEntries.toList
    val remaining = mutable.LinkedHashMap.from(existingEntries.toList.sortBy(existingId).map(entry => existingId(entry) -> entry))
    val matched = mutable.Map[String, T]()

    def pairBy(archiveValue: A => Option[String], existingValue: T => Option[String]): Unit = {
      val candidates = mutable.Map[String, mutable.Queue[T]]()
      remaining.values.foreach { entry =>
        existingValue(entry).foreach(value => candidates.getOrElseUpdate(value, mutable.Queue[T]()).enqueue(entry))
      }
      archive.filterNot(entry => matched.contains(archiveId(entry))).foreach { entry =>
        archiveValue(entry).flatMap(candidates.get).filter(_.nonEmpty).foreach { queue =>
          val existing = queue.dequeue()
          matched += (archiveId(entry) -> existing)
          remaining.remove(existingId(existing))
        }
      }
    }

    pairBy(archiveApiKey, existingApiKey)
    pairBy(archiveName, entry => Some(existingName(entry)))
    ImportMatches(matched.toMap, remaining.values.toList)
  }

}
