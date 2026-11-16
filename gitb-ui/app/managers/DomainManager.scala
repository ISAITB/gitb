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

import exceptions.{AutomationApiException, ErrorCodes}
import managers.translations.Translations.FieldTranslations
import models.automation.UpdateDomainRequest
import models.{Domain, SearchResult}
import persistence.db.PersistenceSchema
import play.api.db.slick.DatabaseConfigProvider
import utils.{CryptoUtil, RepositoryUtils}

import javax.inject.{Inject, Singleton}
import scala.collection.mutable
import scala.collection.mutable.ListBuffer
import scala.concurrent.{ExecutionContext, Future}

@Singleton
class DomainManager @Inject() (domainParameterManager: DomainParameterManager,
                               repositoryUtils: RepositoryUtils,
                               conformanceManager: ConformanceManager,
                               testSuiteManager: TestSuiteManager,
                               specificationManager: SpecificationManager,
                               testResultManager: TestResultManager,
                               automationApiHelper: AutomationApiHelper,
                               dataTranslationManager: DataTranslationManager,
                               dbConfigProvider: DatabaseConfigProvider)
                              (implicit ec: ExecutionContext) extends BaseManager(dbConfigProvider) {

  import dbConfig.profile.api._

  def getDomainById(id: Long): Future[Domain] = {
    DB.run(PersistenceSchema.domains.filter(_.id === id).result.head)
  }

  def getDomainByIdAsync(id: Long): Future[Domain] = {
    DB.run(PersistenceSchema.domains.filter(_.id === id).result.head)
  }

  def getByApiKey(apiKey: String): Future[Option[Domain]] = {
    DB.run(PersistenceSchema.domains.filter(_.apiKey === apiKey).result.headOption)
  }

  /**
   * Checks if domain exists
   */
  def checkDomainExists(domainId: Long): Future[Boolean] = {
    DB.run(
      PersistenceSchema.domains
        .filter(_.id === domainId)
        .exists
        .result
    )
  }

  def getDomainTags(id: Long): Future[Option[String]] = {
    DB.run {
      PersistenceSchema.domains.filter(_.id === id).map(_.tags).result.headOption
    }.map(_.flatten)
  }

  /**
   * Gets the domains (all if no IDs are given), presented in the given language if one is provided.
   */
  def getDomains(ids: Option[List[Long]] = None, snapshotId: Option[Long] = None, language: Option[String] = None): Future[List[Domain]] = {
    val query = if (snapshotId.isDefined) {
      PersistenceSchema.conformanceSnapshotDomains
        .filterOpt(ids)((q, ids) => q.id inSet ids)
        .filter(_.snapshotId === snapshotId.get)
        .sortBy(_.shortname.asc)
        .result
        .map { results =>
          results.map { x =>
            Domain(x.id, x.shortname, x.fullname, x.description, x.reportMetadata, "", None)
          }.toList
        }
    } else {
      PersistenceSchema.domains
        .filterOpt(ids)((q, ids) => q.id inSet ids)
        .sortBy(_.shortname.asc)
        .result
        .map(_.toList)
    }
    DB.run(query).flatMap(dataTranslationManager.translateDomains(_, snapshotId, language))
  }

  def searchDomains(page: Long, limit: Long, filter: Option[String]): Future[SearchResult[Domain]] = {
    DB.run(searchDomainsInternal(page, limit, filter))
  }

  private def searchDomainsInternal(page: Long, limit: Long, filter: Option[String]): DBIO[SearchResult[Domain]] = {
    val queryBuilder = (forCount: Boolean) => {
      val baseQuery = PersistenceSchema.domains
        .filterOpt(filter)((table, filterValue) => {
          val filterValueToUse = toLowercaseLikeParameter(filterValue)
          table.shortname.toLowerCase.like(filterValueToUse) || table.fullname.toLowerCase.like(filterValueToUse) || table.description.getOrElse("").toLowerCase.like(filterValueToUse)
        })
        if (!forCount) {
          baseQuery.sortBy(_.shortname.asc)
        } else {
          baseQuery
        }
    }
    for {
      results <- queryBuilder(false).drop((page - 1) * limit).take(limit).result
      resultCount <- queryBuilder(true).size.result
    } yield SearchResult(results, resultCount)
  }

  def searchCommunityDomains(page: Long, limit: Long, filter: Option[String], communityId: Long): Future[SearchResult[Domain]] = {
    DB.run {
      for {
        communityDomain <- getCommunityDomainInternal(communityId)
        domains <- {
          if (communityDomain.isDefined) {
            val filterValueToUse = filter.map(_.toLowerCase)
            if (filterValueToUse.isEmpty || communityDomain.get.shortname.toLowerCase.contains(filterValueToUse) || communityDomain.get.fullname.toLowerCase.contains(filterValueToUse) || communityDomain.get.description.getOrElse("").toLowerCase.contains(filterValueToUse)) {
              DBIO.successful(SearchResult(List(communityDomain.get), 1))
            } else {
              DBIO.successful(SearchResult(List[Domain](), 0))
            }
          } else {
            // Community has access to all domains.
            searchDomainsInternal(page, limit, filter)
          }
        }
      } yield domains
    }
  }

  def getCommunityDomain(communityId: Long): Future[Option[Domain]] = {
    DB.run(getCommunityDomainInternal(communityId))
  }

  private def getCommunityDomainInternal(communityId: Long): DBIO[Option[Domain]] = {
    PersistenceSchema.communities
      .join(PersistenceSchema.domains).on(_.domain === _.id)
      .filter(_._1.id === communityId)
      .map(_._2)
      .result
      .headOption
  }

  def getDomainOfActor(actorId: Long): Future[Domain] = {
    DB.run(
      PersistenceSchema.actors
        .join(PersistenceSchema.domains).on(_.domain === _.id)
        .filter(_._1.id === actorId)
        .map(x => x._2)
        .result
        .head
    )
  }

  def getDomainOfSpecification(specificationId: Long): Future[Domain] = {
    DB.run(
      PersistenceSchema.domains
        .join(PersistenceSchema.specifications).on(_.id === _.domain)
        .filter(_._2.id === specificationId)
        .map(x => x._1)
        .result
        .head
    )
  }

  def createDomainForImport(domain: Domain): DBIO[Long] = {
    for {
      result <- createDomainInternal(domain, checkApiKeyUniqueness = true)
    } yield result._1
  }

  private def createDomainInternal(domain: Domain, checkApiKeyUniqueness: Boolean): DBIO[(Long, String)] = {
    for {
      replaceApiKey <- {
        if (checkApiKeyUniqueness) {
          PersistenceSchema.domains.filter(_.apiKey === domain.apiKey).exists.result
        } else {
          DBIO.successful(false)
        }
      }
      apiKeyToUse <- {
        if (replaceApiKey) {
          DBIO.successful(CryptoUtil.generateApiKey())
        } else {
          DBIO.successful(domain.apiKey)
        }
      }
      newDomainId <- {
        if (replaceApiKey) {
          PersistenceSchema.domains.returning(PersistenceSchema.domains.map(_.id)) += domain.withApiKey(apiKeyToUse)
        } else {
          PersistenceSchema.domains.returning(PersistenceSchema.domains.map(_.id)) += domain
        }
      }
    } yield (newDomainId, apiKeyToUse)
  }

  def createDomain(domain: Domain, translations: FieldTranslations = Map.empty): Future[Long] = {
    DB.run((for {
      result <- createDomainInternal(domain, checkApiKeyUniqueness = false)
      _ <- dataTranslationManager.replaceAction(DataTranslationManager.EntityDomain, result._1.toString, translations)
    } yield result._1).transactionally).flatMap { domainId =>
      dataTranslationManager.changed(DataTranslationManager.EntityDomain, Some(domainId.toString)).map(_ => domainId)
    }
  }

  def createDomain(domain: Domain, checkApiKeyUniqueness: Boolean, translations: FieldTranslations): Future[String] = {
    DB.run((for {
      result <- createDomainInternal(domain, checkApiKeyUniqueness)
      _ <- dataTranslationManager.replaceAction(DataTranslationManager.EntityDomain, result._1.toString, translations)
    } yield result).transactionally).flatMap { result =>
      (if (translations.nonEmpty) dataTranslationManager.changed(DataTranslationManager.EntityDomain, Some(result._1.toString)) else Future.successful(())).map(_ => result._2)
    }
  }

  def updateDomain(domainId: Long, shortName: String, fullName: String, description: Option[String], reportMetadata: Option[String], tags: Option[String], translations: FieldTranslations = Map.empty): Future[Unit] = {
    DB.run((for {
      _ <- updateDomainInternal(domainId, shortName, fullName, description, reportMetadata, None, tags)
      _ <- dataTranslationManager.replaceAction(DataTranslationManager.EntityDomain, domainId.toString, translations)
    } yield ()).transactionally).flatMap { _ =>
      if (translations.nonEmpty) dataTranslationManager.changed(DataTranslationManager.EntityDomain, Some(domainId.toString)) else Future.successful(())
    }
  }

  def updateDomainThroughAutomationApi(updateRequest: UpdateDomainRequest): Future[Unit] = {
    val action = for {
      domain <- {
        if (updateRequest.domainApiKey.isDefined) {
          PersistenceSchema.domains
            .filter(_.apiKey === updateRequest.domainApiKey.get)
            .result
            .headOption
        } else if (updateRequest.communityApiKey.isDefined) {
          PersistenceSchema.communities
            .join(PersistenceSchema.domains).on(_.domain === _.id)
            .filter(_._1.apiKey === updateRequest.communityApiKey.get)
            .filter(_._1.domain.isDefined)
            .map(_._2)
            .result
            .headOption
        } else {
          DBIO.successful(None)
        }
      }
      _ <- {
        if (domain.isEmpty) {
          throw AutomationApiException(ErrorCodes.API_DOMAIN_NOT_FOUND, "No domain found for the provided API key")
        } else {
          PersistenceSchema.domains.filter(_.id === domain.get.id).map(x => (x.shortname, x.fullname, x.description, x.reportMetadata)).update((
            updateRequest.shortName.getOrElse(domain.get.shortname),
            updateRequest.fullName.getOrElse(domain.get.fullname),
            updateRequest.description.getOrElse(domain.get.description),
            updateRequest.reportMetadata.getOrElse(domain.get.reportMetadata)
          )).andThen(dataTranslationManager.replaceAction(DataTranslationManager.EntityDomain, domain.get.id.toString, updateRequest.translations))
        }
      }
    } yield domain.map(_.id)
    DB.run(action.transactionally).flatMap { domainId =>
      if (updateRequest.translations.nonEmpty && domainId.isDefined) {
        dataTranslationManager.changed(DataTranslationManager.EntityDomain, domainId.map(_.toString))
      } else {
        Future.successful(())
      }
    }
  }

  def updateDomainInternal(domainId: Long, shortName: String, fullName: String, description: Option[String], reportMetadata: Option[String], apiKey: Option[String], tags: Option[String]): DBIO[_] = {
    for {
      replaceApiKey <- {
        if (apiKey.isDefined) {
          PersistenceSchema.domains.filter(_.apiKey === apiKey.get).filter(_.id =!= domainId).exists.result
        } else {
          DBIO.successful(false)
        }
      }
      _ <- {
        if (apiKey.isDefined) {
          val apiKeyToUse = if (replaceApiKey) CryptoUtil.generateApiKey() else apiKey.get
          PersistenceSchema.domains.filter(_.id === domainId)
            .map(x => (x.shortname, x.fullname, x.description, x.reportMetadata, x.apiKey, x.tags))
            .update((shortName, fullName, description, reportMetadata, apiKeyToUse, tags))
        } else {
          PersistenceSchema.domains.filter(_.id === domainId)
            .map(x => (x.shortname, x.fullname, x.description, x.reportMetadata, x.tags))
            .update((shortName, fullName, description, reportMetadata, tags))
        }
      }
      _ <- {
        testResultManager.updateForUpdatedDomain(domainId, shortName)
      }
    } yield ()
  }

  private def removeDomainFromCommunities(domainId: Long, onSuccess: mutable.ListBuffer[() => _]): DBIO[_] = {
    for {
      communityIds <- PersistenceSchema.communities.filter(_.domain === domainId).map(x => x.id).result
      _ <- {
        val actions = ListBuffer[DBIO[_]]()
        communityIds.foreach { communityId =>
          // Delete conformance statements
          actions += conformanceManager.deleteConformanceStatementsForDomainAndCommunity(communityId, domainId, onSuccess)
          // Set domain of community to null
          actions += (for {x <- PersistenceSchema.communities if x.domain === domainId} yield x.domain).update(None)
        }
        toDBIO(actions)
      }
    } yield ()
  }

  def deleteDomainInternal(domain: Long, onSuccessCalls: ListBuffer[() => _]): DBIO[_] = {
    for {
      _ <- removeDomainFromCommunities(domain, onSuccessCalls)
      _ <- specificationManager.deleteSpecificationByDomain(domain, onSuccessCalls)
      groupIds <- PersistenceSchema.specificationGroups.filter(_.domain === domain).map(_.id).result
      _ <- PersistenceSchema.specificationGroups.filter(_.domain === domain).delete
      _ <- dataTranslationManager.deleteAction(DataTranslationManager.EntitySpecificationGroup, groupIds.map(_.toString))
      sharedTestSuiteIds <- PersistenceSchema.testSuites.filter(_.domain === domain).map(_.id).result
      _ <- DBIO.seq(sharedTestSuiteIds.map(testSuiteManager.undeployTestSuite(_, onSuccessCalls)): _*)
      _ <- testResultManager.updateForDeletedDomain(domain)
      _ <- domainParameterManager.deleteTestServices(domain)
      _ <- domainParameterManager.deleteDomainParameters(domain, onSuccessCalls)
      domainMessageIds <- PersistenceSchema.conformanceOverviewCertificateMessages.filter(row => row.domain.isDefined && row.domain === domain).map(_.id).result
      _ <- dataTranslationManager.deleteAction(DataTranslationManager.EntityConformanceOverviewCertificateMessage, domainMessageIds.map(_.toString))
      _ <- PersistenceSchema.conformanceOverviewCertificateMessages.filter(row => row.domain.isDefined && row.domain === domain).delete
      _ <- PersistenceSchema.conformanceSnapshotResults.filter(_.domainId === domain).map(_.domainId).update(domain * -1)
      _ <- PersistenceSchema.conformanceSnapshotDomains.filter(_.id === domain).map(_.id).update(domain * -1)
      _ <- PersistenceSchema.conformanceSnapshotDomainParameters.filter(_.domainId === domain).map(_.domainId).update(domain * -1)
      _ <- PersistenceSchema.conformanceSnapshotOverviewCertificateMessages.filter(row => row.domainId.isDefined && row.domainId === domain).map(_.domainId).update(Some(domain * -1))
      _ <- PersistenceSchema.domains.filter(_.id === domain).delete
      _ <- dataTranslationManager.deleteAction(DataTranslationManager.EntityDomain, List(domain.toString))
      _ <- {
        onSuccessCalls += (() => {
          repositoryUtils.deleteDomainTestSuiteFolder(domain)
          dataTranslationManager.changed(DataTranslationManager.EntityDomain, Some(domain.toString))
          dataTranslationManager.changed(DataTranslationManager.EntitySpecificationGroup, None)
        })
        DBIO.successful(())
      }
    } yield ()
  }

  def deleteDomain(domain: Long): Future[Unit] = {
    val onSuccessCalls = mutable.ListBuffer[() => _]()
    val action = deleteDomainInternal(domain, onSuccessCalls)
    DB.run(
      dbActionFinalisation(Some(onSuccessCalls), None, action).transactionally
    ).map(_ => ())
  }

  def deleteDomainThroughAutomationApi(apiKey: String): Future[Unit] = {
    val onSuccessCalls = mutable.ListBuffer[() => _]()
    val action = for {
      domainId <- automationApiHelper.getDomainIdByDomainApiKey(apiKey)
      _ <- deleteDomainInternal(domainId, onSuccessCalls)
    } yield ()
    DB.run(dbActionFinalisation(Some(onSuccessCalls), None, action).transactionally)
  }

  def getDomainThroughAutomationApi(communityKey: String, domainKey: String): Future[Domain] = {
    DB.run {
      for {
        communityDomain <- automationApiHelper.getDomainIdByCommunity(communityKey)
        domain <- PersistenceSchema.domains
          .filter(_.apiKey === domainKey)
          .result
          .headOption
        domainToReturn <- {
          if (domain.isEmpty || (communityDomain.isDefined && domain.get.id != communityDomain.get)) {
            throw AutomationApiException(ErrorCodes.API_DOMAIN_NOT_FOUND, "Unable to find a domain with the provided API key")
          } else {
            DBIO.successful(domain.get)
          }
        }
      } yield domainToReturn
    }
  }

  def getCommunityDomainThroughAutomationApi(communityKey: String): Future[Domain] = {
    DB.run {
      for {
        communityDomain <- automationApiHelper.getDomainIdByCommunity(communityKey)
        domains <- PersistenceSchema.domains
          .filterOpt(communityDomain)((q, domainId) => q.id === domainId)
          .sortBy(_.shortname.asc)
          .result
        domain <- {
          if (domains.isEmpty) {
            throw AutomationApiException(ErrorCodes.API_DOMAIN_NOT_FOUND, "Unable to find a domain linked to the community")
          } else if (domains.size > 1) {
            throw AutomationApiException(ErrorCodes.API_MULTIPLE_DOMAINS_FOUND, "Multiple domains found for the community - retrieve a specific one by providing its API key")
          } else {
            DBIO.successful(domains.head)
          }
        }
      } yield domain
    }
  }

  def searchDomainsThroughAutomationApi(communityKey: String, name: Option[String]): Future[Seq[Domain]] = {
    val pattern = toLowercaseLikeParameter(name)
    DB.run {
      for {
        communityDomain <- automationApiHelper.getDomainIdByCommunity(communityKey)
        domains <- PersistenceSchema.domains
          .filterOpt(communityDomain)((q, domainId) => q.id === domainId)
          .filterOpt(pattern)((q, p) => q.shortname.toLowerCase.like(p) || q.fullname.toLowerCase.like(p))
          .sortBy(_.shortname.asc)
          .result
      } yield domains
    }
  }
}
