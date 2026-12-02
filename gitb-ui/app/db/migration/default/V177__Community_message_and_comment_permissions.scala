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

package db.migration.default

import org.flywaydb.core.api.migration.{BaseJavaMigration, Context}
import org.slf4j.LoggerFactory

import java.sql.Connection
import scala.util.Using

/**
 * Community permissions allowing organisation users to use internal messages and to comment on test sessions (both
 * enabled by default).
 *
 * These columns were introduced in patch release 1.30.7 through migration V162.1, after the development branch had
 * already moved past V162.
 * This migration is therefore idempotent, adding each column only if it doesn't already exist, so that it works for:
 * - a database created from scratch (baseline B162 and subsequent migrations, without V162.1): the columns are added;
 * - a database migrated from a 1.30.7 (or later 1.30.x) release where V162.1 was applied: nothing is done;
 * - an existing database already past V162 for which V162.1 was never applied: the columns are added.
 * Note that for databases migrated from 1.30.7 the schema history will contain both V162.1 and V177.
 */
class V177__Community_message_and_comment_permissions extends BaseJavaMigration {

  private val LOG = LoggerFactory.getLogger(classOf[V177__Community_message_and_comment_permissions])

  override def migrate(context: Context): Unit = {
    val connection = context.getConnection
    addColumnIfMissing(connection, "allow_internal_messages")
    addColumnIfMissing(connection, "allow_session_comments")
  }

  private def addColumnIfMissing(connection: Connection, column: String): Unit = {
    val exists = Using.resource(connection.prepareStatement(
      "SELECT COUNT(*) FROM `information_schema`.`columns` WHERE `table_schema` = DATABASE() AND LOWER(`table_name`) = 'communities' AND `column_name` = ?")) { statement =>
      statement.setString(1, column)
      Using.resource(statement.executeQuery()) { rs =>
        rs.next() && rs.getInt(1) > 0
      }
    }
    if (exists) {
      LOG.info("Column communities.{} already exists (added by migration V162.1 of release 1.30.7)", column)
    } else {
      Using.resource(connection.createStatement()) { statement =>
        statement.execute(s"ALTER TABLE `communities` ADD COLUMN `$column` TINYINT DEFAULT 1 NOT NULL")
      }
    }
  }

}
