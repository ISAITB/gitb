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

package managers

import managers.breadcrumb.{BreadcrumbLabelRequest, BreadcrumbLabelResponse}
import models.Constants
import persistence.db.PersistenceSchema
import play.api.db.slick.DatabaseConfigProvider

import javax.inject.{Inject, Singleton}
import scala.concurrent.{ExecutionContext, Future}

@Singleton
class BreadcrumbManager @Inject() (dbConfigProvider: DatabaseConfigProvider,
                                   dataTranslationManager: DataTranslationManager)
                                  (implicit ec: ExecutionContext) extends BaseManager(dbConfigProvider) {

  import dbConfig.profile.api._

  /**
   * The short name of an entity in the given language (the base name if there is no translation).
   */
  private def shortNameAction(entityType: String, id: Long, baseName: String, language: String): DBIO[String] = {
    dataTranslationManager.overlayAction(entityType, List(id.toString), List(DataTranslationManager.FieldShortName), language).map { texts =>
      texts.getOrElse((id.toString, DataTranslationManager.FieldShortName), baseName)
    }
  }

  def getLabels(ids: BreadcrumbLabelRequest, language: String): Future[BreadcrumbLabelResponse] = {
    DB.run(for {
      // User info to apply restrictions.
      userInfo <- PersistenceSchema.users.filter(_.id === ids.userId)
        .join(PersistenceSchema.organizations).on(_.organization === _.id)
        .join(PersistenceSchema.communities).on(_._2.community === _.id)
        .map(x => (x._1._2.id, x._2.id, x._2.domain, x._1._2.adminOrganization)) // 1: Organisation ID, 2: Community ID, 3: Domain ID, 4: Admin organisation
        .result.head
      // Domain.
      domain <- {
        if (ids.domain.isDefined && (userInfo._3.isEmpty || userInfo._3.get == ids.domain.get)) {
          for {
            base <- PersistenceSchema.domains.filter(_.id === ids.domain.get).map(x => (x.id, x.shortname)).result.headOption
            name <- base match {
              case Some((id, shortName)) => shortNameAction(DataTranslationManager.EntityDomain, id, shortName, language).map(Some(_))
              case None => DBIO.successful(None)
            }
          } yield name
        } else {
          DBIO.successful(None)
        }
      }
      // Specification group.
      specificationGroup <- {
        if (ids.specificationGroup.isDefined) {
          for {
            base <- PersistenceSchema.specificationGroups
              .filter(_.id === ids.specificationGroup.get)
              // Filter also by the user's assigned domain unless no domain is assigned (e.g. for a Test Bed admin).
              .filterOpt(userInfo._3)((q, id) => q.domain === id)
              .map(x => (x.id, x.shortname)).result.headOption
            name <- base match {
              case Some((id, shortName)) => shortNameAction(DataTranslationManager.EntitySpecificationGroup, id, shortName, language).map(Some(_))
              case None => DBIO.successful(None)
            }
          } yield name
        } else {
          DBIO.successful(None)
        }
      }
      // Specification.
      specification <- {
        if (ids.specification.isDefined) {
          for {
            base <- PersistenceSchema.specifications
              .joinLeft(PersistenceSchema.specificationGroups).on(_.group === _.id)
              .filter(_._1.id === ids.specification.get)
              // Filter also by the user's assigned domain unless no domain is assigned (e.g. for a Test Bed admin).
              .filterOpt(userInfo._3)((q, id) => q._1.domain === id)
              .map(x => (x._1.id, x._1.shortname, x._2.map(_.id), x._2.map(_.shortname))).result.headOption // 1: Specification ID, 2: Specification name, 3: Group ID, 4: Group name
            name <- base match {
              case Some((specId, specName, groupId, groupName)) =>
                for {
                  translatedSpec <- shortNameAction(DataTranslationManager.EntitySpecification, specId, specName, language)
                  translatedGroup <- (groupId, groupName) match {
                    case (Some(id), Some(name)) => shortNameAction(DataTranslationManager.EntitySpecificationGroup, id, name, language).map(Some(_))
                    case _ => DBIO.successful(None)
                  }
                } yield Some(translatedGroup.map(_ + " - ").getOrElse("") + translatedSpec)
              case None => DBIO.successful(None)
            }
          } yield name
        } else {
          DBIO.successful(None)
        }
      }
      // Actor.
      actor <- {
        if (ids.actor.isDefined) {
          PersistenceSchema.actors
            .filter(_.id === ids.actor.get)
            // Filter also by the user's assigned domain unless no domain is assigned (e.g. for a Test Bed admin).
            .filterOpt(userInfo._3)((q, id) => q.domain === id)
            .map(_.actorId).result.headOption
        } else {
          DBIO.successful(None)
        }
      }
      // Community.
      community <- {
        if (ids.community.isDefined && (ids.community.get == userInfo._2 || userInfo._2 == Constants.DefaultCommunityId)) {
          // Return own community, or other community only if this is a Test Bed admin.
          for {
            base <- PersistenceSchema.communities
              .filter(_.id === ids.community)
              .map(x => (x.id, x.shortname)).result.headOption
            name <- base match {
              case Some((id, shortName)) => shortNameAction(DataTranslationManager.EntityCommunity, id, shortName, language).map(Some(_))
              case None => DBIO.successful(None)
            }
          } yield name
        } else {
          DBIO.successful(None)
        }
      }
      // Organisation.
      organisation <- {
        if (ids.organisation.isDefined && (ids.organisation.get == userInfo._1 || userInfo._4)) {
          // Return own organisation, or other organisation is this is a Test Bed or community admin.
          PersistenceSchema.organizations
            .filter(_.id === ids.organisation.get)
            // If not a Test Bed amin filter by the user's own community.
            .filterIf(userInfo._2 != Constants.DefaultCommunityId)(_.community === userInfo._2)
            .map(_.shortname).result.headOption
        } else {
          DBIO.successful(None)
        }
      }
      // System.
      system <- {
        if (ids.system.isDefined) {
          PersistenceSchema.systems
            .join(PersistenceSchema.organizations).on(_.owner === _.id)
            .filter(_._1.id === ids.system.get)
            // If this is not the Test Bed admin filter by the user's own community.
            .filterIf(userInfo._2 != Constants.DefaultCommunityId)(_._2.community === userInfo._2)
            // If this is not a Test Bed or community admin filter by the user's own organisation.
            .filterIf(!userInfo._4)(_._1.owner === userInfo._1)
            .map(_._1.shortname).result.headOption
        } else {
          DBIO.successful(None)
        }
      }
    } yield BreadcrumbLabelResponse(domain, specificationGroup, specification, actor, community, organisation, system))
  }

}
