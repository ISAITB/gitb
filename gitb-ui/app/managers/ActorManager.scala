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

import exceptions.{AutomationApiException, ErrorCodes, UserException}
import managers.translations.Translations.FieldTranslations
import models.Enums.TestResultStatus
import models.automation.{CreateActorRequest, UpdateActorRequest}
import models._
import persistence.db.PersistenceSchema
import play.api.db.slick.DatabaseConfigProvider
import slick.dbio.DBIOAction
import utils.{CryptoUtil, RepositoryUtils}

import javax.inject.{Inject, Singleton}
import scala.collection.mutable
import scala.collection.mutable.ListBuffer
import scala.concurrent.{ExecutionContext, Future}

@Singleton
class ActorManager @Inject() (repositoryUtils: RepositoryUtils,
                              testResultManager: TestResultManager,
                              endPointManager: EndPointManager,
                              automationApiHelper: AutomationApiHelper,
                              dataTranslationManager: DataTranslationManager,
                              dbConfigProvider: DatabaseConfigProvider)
                             (implicit ec: ExecutionContext) extends BaseManager(dbConfigProvider) {

  import dbConfig.profile.api._

  /**
   * Checks if actor exists
   */
  def checkActorExistsInSpecification(actorId: String, specificationId: Long, otherThanId: Option[Long]): Future[Boolean] = {
    var query = PersistenceSchema.actors
      .join(PersistenceSchema.specificationHasActors).on(_.id === _.actorId)
    query = query
      .filter(_._1.actorId === actorId)
      .filter(_._2.specId === specificationId)
    if (otherThanId.isDefined) {
      query = query.filter(_._1.id =!= otherThanId.get)
    }
    val actor = query.result.headOption
    DB.run(actor).map(_.isDefined)
  }

  def deleteActorWrapper(actorId: Long): Future[Unit] = {
    val onSuccessCalls = mutable.ListBuffer[() => _]()
    val dbAction = deleteActor(actorId, onSuccessCalls)
    DB.run(dbActionFinalisation(Some(onSuccessCalls), None, dbAction).transactionally).map(_ => ())
  }

  def deleteActor(actorId: Long, onSuccessCalls: mutable.ListBuffer[() => _]): DBIO[_] = {
    delete(actorId, onSuccessCalls)
  }

  def deleteActorThroughAutomationApi(actorApiKey: String, communityApiKey: String): Future[Unit] = {
    val onSuccessCalls = mutable.ListBuffer[() => _]()
    val action = for {
      domainId <- automationApiHelper.getDomainIdByCommunity(communityApiKey)
      actorId <- PersistenceSchema.actors
        .filterOpt(domainId)((q, id) => q.domain === id)
        .filter(_.apiKey === actorApiKey)
        .map(_.id)
        .result
        .headOption
      _ <- {
        if (actorId.isEmpty) {
          throw AutomationApiException(ErrorCodes.API_ACTOR_NOT_FOUND, "No actor found for the provided API keys")
        } else {
          deleteActor(actorId.get, onSuccessCalls)
        }
      }
    } yield ()
    DB.run(dbActionFinalisation(Some(onSuccessCalls), None, action).transactionally)
  }

  private def delete(actorId: Long, onSuccessCalls: mutable.ListBuffer[() => _]): DBIO[_] = {
    for {
      specificationId <- PersistenceSchema.specificationHasActors.filter(_.actorId === actorId).map(_.specId).result.head
      _ <- testResultManager.updateForDeletedActor(actorId)
      _ <- PersistenceSchema.testCaseHasActors.filter(_.actor === actorId).delete
      _ <- PersistenceSchema.testSuiteHasActors.filter(_.actor === actorId).delete
      _ <- PersistenceSchema.systemImplementsActors.filter(_.actorId === actorId).delete
      _ <- PersistenceSchema.specificationHasActors.filter(_.actorId === actorId).delete
      _ <- endPointManager.deleteEndPointByActor(actorId, onSuccessCalls)
      _ <- PersistenceSchema.conformanceResults.filter(_.actor === actorId).delete
      _ <- PersistenceSchema.conformanceSnapshotResults.filter(_.actorId === actorId).map(_.actorId).update(actorId * -1)
      _ <- PersistenceSchema.conformanceSnapshotActors.filter(_.id === actorId).map(_.id).update(actorId * -1)
      _ <- PersistenceSchema.conformanceSnapshotActorDocumentation.filter(_.id === actorId).map(_.id).update(actorId * -1)
      _ <- PersistenceSchema.actorDocumentation.filter(_.id === actorId).delete
      _ <- PersistenceSchema.actorPropertyDocumentation.filter(_.actor === actorId).delete
      _ <- PersistenceSchema.actors.filter(_.id === actorId).delete
      _ <- dataTranslationManager.deleteAction(DataTranslationManager.EntityActor, List(actorId.toString))
      _ <- {
        onSuccessCalls += (() => dataTranslationManager.changed(DataTranslationManager.EntityActor, Some(actorId.toString)))
        onSuccessCalls += (() => repositoryUtils.deleteActorBadges(specificationId, actorId))
        DBIO.successful(())
      }
    } yield ()
  }

  def updateActorWrapper(id: Long, actorId: String, name: String, description: Option[String], reportMetadata: Option[String], default: Option[Boolean], hidden: Boolean, actorArchived: Boolean, displayOrder: Option[Short], specificationId: Long, documentation: Option[String], badges: BadgeInfo, translations: FieldTranslations = Map.empty): Future[Unit] = {
    val onSuccessCalls = mutable.ListBuffer[() => _]()
    val dbAction = updateActor(id, actorId, name, description, reportMetadata, default, hidden, actorArchived, displayOrder, specificationId, None, checkApiKeyUniqueness = false, Some(documentation), Some(badges), onSuccessCalls, translations = translations)
    DB.run(dbActionFinalisation(Some(onSuccessCalls), None, dbAction).transactionally).map(_ => ())
  }

  def updateActorThroughAutomationApi(updateRequest: UpdateActorRequest): Future[Unit] = {
    val onSuccessCalls = mutable.ListBuffer[() => _]()
    val action = for {
      domainId <- automationApiHelper.getDomainIdByCommunity(updateRequest.communityApiKey)
      // Load existing actor information (actor data and specification ID).
      actorInfo <- {
        for {
          actorInfo <- PersistenceSchema.actors
            .join(PersistenceSchema.specificationHasActors).on(_.id === _.actorId)
            .filterOpt(domainId)((q, id) => q._1.domain === id)
            .filter(_._1.apiKey === updateRequest.actorApiKey)
            .map(x => (x._1, x._2.specId))
            .result
            .headOption
          _ <- {
            if (actorInfo.isEmpty) {
              throw AutomationApiException(ErrorCodes.API_ACTOR_NOT_FOUND, "No actor found for the provided API keys")
            } else {
              DBIO.successful(())
            }
          }
        } yield actorInfo.get
      }
      // If the identifier has changed ensure it remains unique.
      _ <- {
        if (updateRequest.identifier.isDefined && updateRequest.identifier.get != actorInfo._1.actorId) {
          ensureActorIdentifierIsUnique(actorInfo._2, updateRequest.identifier.get, Some(actorInfo._1.id))
        } else {
          DBIO.successful(())
        }
      }
      _ <- updateActor(
        actorInfo._1.id,
        updateRequest.identifier.getOrElse(actorInfo._1.actorId),
        updateRequest.name.getOrElse(actorInfo._1.name),
        updateRequest.description.getOrElse(actorInfo._1.description),
        updateRequest.reportMetadata.getOrElse(actorInfo._1.reportMetadata),
        updateRequest.default.getOrElse(actorInfo._1.default),
        updateRequest.hidden.getOrElse(actorInfo._1.hidden),
        updateRequest.archived.getOrElse(actorInfo._1.actorArchived),
        updateRequest.displayOrder.getOrElse(actorInfo._1.displayOrder),
        actorInfo._2,
        None,
        checkApiKeyUniqueness = false,
        None, // documentation not supported via automation API
        None,
        onSuccessCalls,
        translations = updateRequest.translations
      )
    } yield ()
    DB.run(dbActionFinalisation(Some(onSuccessCalls), None, action).transactionally)
  }

  def updateActor(id: Long, actorId: String, name: String, description: Option[String], reportMetadata: Option[String], default: Option[Boolean], hidden: Boolean, actorArchived: Boolean, displayOrder: Option[Short], specificationId: Long, apiKey: Option[String], checkApiKeyUniqueness: Boolean, documentation: Option[Option[String]], badges: Option[BadgeInfo], onSuccessCalls: mutable.ListBuffer[() => _], propertyDocumentation: Option[Option[String]] = None, translations: FieldTranslations = Map.empty): DBIO[_] = {
    var defaultToSet: Option[Boolean] = null
    if (default.isEmpty) {
      defaultToSet = Some(false)
    } else {
      defaultToSet = default
    }
    for  {
      _ <- {
        val q1 = for {a <- PersistenceSchema.actors if a.id === id} yield (a.name, a.desc, a.reportMetadata, a.actorId, a.default, a.hidden, a.displayOrder)
        q1.update((name, description, reportMetadata, actorId, defaultToSet, hidden, displayOrder))
      }
      specificationArchived <- isSpecificationArchived(specificationId)
      _ <- PersistenceSchema.actors.filter(_.id === id).map(a => (a.actorArchived, a.archived)).update((actorArchived, actorArchived || specificationArchived))
      replaceApiKey <- {
        if (apiKey.isDefined && checkApiKeyUniqueness) {
          PersistenceSchema.actors.filter(_.apiKey === apiKey.get).filter(_.id =!= id).exists.result
        } else {
          DBIO.successful(false)
        }
      }
      _ <- {
        if (apiKey.isDefined) {
          val apiKeyToUse = if (replaceApiKey) CryptoUtil.generateApiKey() else apiKey.get
          PersistenceSchema.actors.filter(_.id === id).map(_.apiKey).update(apiKeyToUse)
        } else {
          DBIO.successful(())
        }
      }
      _ <- {
        if (default.isDefined && default.get) {
          // Ensure no other default actors are defined.
          setOtherActorsAsNonDefault(id, specificationId)
        } else {
          DBIOAction.successful(())
        }
      }
      _ <- {
        if (badges.isDefined) {
          onSuccessCalls += (() => updateActorBadges(specificationId, id, badges.get.forWeb, badges.get.forReport))
        }
        DBIO.successful(())
      }
      _ <- {
        documentation match {
          case Some(doc) => upsertOrDeleteActorDocumentation(id, doc)
          case None => DBIO.successful(())
        }
      }
      _ <- {
        propertyDocumentation match {
          case Some(doc) => upsertOrDeleteActorPropertyDocumentation(id, doc)
          case None => DBIO.successful(())
        }
      }
      _ <- dataTranslationManager.replaceAction(DataTranslationManager.EntityActor, id.toString, translations)
      _ <- {
        if (translations.nonEmpty) {
          onSuccessCalls += (() => dataTranslationManager.changed(DataTranslationManager.EntityActor, Some(id.toString)))
        }
        DBIO.successful(())
      }
      _ <- testResultManager.updateForUpdatedActor(id, name)
    } yield()
  }

  private def isSpecificationArchived(specificationId: Long): DBIO[Boolean] = {
    PersistenceSchema.specifications.filter(_.id === specificationId).map(_.archived).result.headOption.map(_.getOrElse(false))
  }

  private def upsertOrDeleteActorDocumentation(actorId: Long, documentation: Option[String]): DBIO[_] = {
    if (documentation.isDefined && documentation.get.nonEmpty) {
      PersistenceSchema.actorDocumentation.insertOrUpdate(models.ActorDocumentation(actorId, documentation.get))
    } else {
      PersistenceSchema.actorDocumentation.filter(_.id === actorId).delete
    }
  }

  def getActorDocumentation(actorId: Long): Future[Option[String]] = {
    DB.run(PersistenceSchema.actorDocumentation.filter(_.id === actorId).map(_.documentation).result.headOption)
  }

  private def upsertOrDeleteActorPropertyDocumentation(actorId: Long, documentation: Option[String]): DBIO[_] = {
    if (documentation.exists(_.nonEmpty)) {
      for {
        existingId <- PersistenceSchema.actorPropertyDocumentation.filter(_.actor === actorId).map(_.id).result.headOption
        _ <- existingId match {
          case Some(existing) => PersistenceSchema.actorPropertyDocumentation.filter(_.id === existing).map(_.documentation).update(documentation.get)
          case None => PersistenceSchema.actorPropertyDocumentation += models.ActorPropertyDocumentation(0L, actorId, documentation.get)
        }
      } yield ()
    } else {
      PersistenceSchema.actorPropertyDocumentation.filter(_.actor === actorId).delete
    }
  }

  def getActorPropertyDocumentation(actorId: Long): Future[Option[String]] = {
    DB.run(PersistenceSchema.actorPropertyDocumentation.filter(_.actor === actorId).map(_.documentation).result.headOption)
  }

  def updateActorPropertyDocumentationWrapper(actorId: Long, documentation: Option[String], translations: FieldTranslations = Map.empty): Future[Unit] = {
    val action = for {
      _ <- upsertOrDeleteActorPropertyDocumentation(actorId, documentation)
      _ <- dataTranslationManager.replaceAction(DataTranslationManager.EntityActor, actorId.toString, translations)
    } yield ()
    DB.run(action.transactionally).flatMap { _ =>
      if (translations.nonEmpty) dataTranslationManager.changed(DataTranslationManager.EntityActor, Some(actorId.toString)) else Future.successful(())
    }
  }

  /**
   * The documentation of the properties of an actor in a language (if translated, otherwise as recorded).
   */
  def getActorPropertyDocumentationForLanguage(actorId: Long, language: String): Future[Option[String]] = {
    getActorPropertyDocumentation(actorId).flatMap { documentation =>
      if (documentation.isEmpty) {
        Future.successful(documentation)
      } else {
        dataTranslationManager.overlay(DataTranslationManager.EntityActor, List(actorId.toString), List(DataTranslationManager.FieldPropertyDocumentation), language).map { translations =>
          translations.get((actorId.toString, DataTranslationManager.FieldPropertyDocumentation)).orElse(documentation)
        }
      }
    }
  }

  def getById(id: Long): Future[Option[Actors]] = {
    DB.run(PersistenceSchema.actors.filter(_.id === id).result.headOption)
  }

  def getActorDomainIds(actorIds: Iterable[Long]): Future[Set[Long]] = {
    DB.run(
      PersistenceSchema.actors
        .filter(_.id inSet actorIds)
        .map(_.domain)
        .distinct
        .result
    ).map(_.toSet)
  }

  def getActorDomainId(actorId: Long): Future[Long] = {
    DB.run(
      PersistenceSchema.actors
        .filter(_.id === actorId)
        .map(_.domain)
        .result
        .head
    )
  }

  private def setOtherActorsAsNonDefault(defaultActorId: Long, specificationId: Long) = {
    val actions = (for {
      actorIds <- PersistenceSchema.specificationHasActors
        .filter(_.specId === specificationId)
        .map(e => e.actorId)
        .result
      _ <- DBIO.seq(actorIds.map(actorId =>
        if (actorId != defaultActorId) {
          val q = for (a <- PersistenceSchema.actors if a.id === actorId) yield a.default
          q.update(Some(false))
        } else {
          DBIOAction.successful(())
        }
      ): _*)
    } yield()).transactionally
    actions
  }

  def createActorWrapper(actor: Actors, specificationId: Long, documentation: Option[String], badges: BadgeInfo, translations: FieldTranslations = Map.empty): Future[Long] = {
    val onSuccessCalls = mutable.ListBuffer[() => _]()
    val dbAction = for {
      // New actors cannot be added to an archived specification.
      specificationArchived <- isSpecificationArchived(specificationId)
      _ <- if (specificationArchived) {
        DBIO.failed(UserException(ErrorCodes.INVALID_REQUEST, I18nMessage("error.actor.archivedSpecification")))
      } else {
        DBIO.successful(())
      }
      actorId <- createActor(actor, specificationId, checkApiKeyUniqueness = false, documentation, Some(badges), onSuccessCalls, translations = translations)
    } yield actorId
    DB.run(dbActionFinalisation(Some(onSuccessCalls), None, dbAction).transactionally)
  }

  private def ensureActorIdentifierIsUnique(specificationId: Long, actorIdentifier: String, actorIdToIgnore: Option[Long]): DBIO[_] = {
    for {
      actorIdentifierExists <- PersistenceSchema.actors
        .join(PersistenceSchema.specificationHasActors).on(_.id === _.actorId)
        .filter(_._1.actorId === actorIdentifier)
        .filter(_._2.specId === specificationId)
        .filterOpt(actorIdToIgnore)((q, id) => q._1.id =!= id)
        .exists
        .result
      _ <- {
        if (actorIdentifierExists) {
          throw AutomationApiException(ErrorCodes.API_ACTOR_IDENTIFIER_EXISTS, "The specification already defines an actor with the provided identifier")
        } else {
          DBIO.successful(())
        }
      }
    } yield ()
  }

  def getActorThroughAutomationApi(communityKey: String, actorKey: String): Future[Actors] = {
    DB.run {
      for {
        communityDomain <- automationApiHelper.getDomainIdByCommunity(communityKey)
        actor <- PersistenceSchema.actors
          .filter(_.apiKey === actorKey)
          .filterOpt(communityDomain)((q, domain) => q.domain === domain)
          .result
          .headOption
        actorToReturn <- {
          if (actor.isEmpty) {
            throw AutomationApiException(ErrorCodes.API_ACTOR_NOT_FOUND, "No actor found for the provided API keys")
          } else {
            DBIO.successful(actor.get)
          }
        }
      } yield actorToReturn
    }
  }

  def searchActorsThroughAutomationApi(communityKey: String, specificationKey: String, name: Option[String]): Future[Seq[Actors]] = {
    val param = toLowercaseLikeParameter(name)
    DB.run {
      for {
        domainId <- automationApiHelper.getDomainIdByCommunity(communityKey)
        specificationId <- PersistenceSchema.specifications
          .filter(_.apiKey === specificationKey)
          .filterOpt(domainId)((q, d) => q.domain === d)
          .map(_.id)
          .result
          .headOption
          .map { result =>
            if (result.isEmpty) {
              throw AutomationApiException(ErrorCodes.API_SPECIFICATION_NOT_FOUND, "No specification found for the provided API keys")
            } else {
              result.get
            }
          }
        actors <- PersistenceSchema.actors
          .join(PersistenceSchema.specificationHasActors).on(_.id === _.actorId)
          .filter(_._2.specId === specificationId)
          .filter(_._1.domain === domainId)
          .filterOpt(param)((q, p) => q._1.actorId.toLowerCase.like(p) || q._1.name.toLowerCase.like(p))
          .map(_._1)
          .sortBy(_.actorId.asc)
          .result
      } yield actors
    }
  }

  def createActorThroughAutomationApi(input: CreateActorRequest): Future[String] = {
    val onSuccessCalls = mutable.ListBuffer[() => _]()
    val action = for {
      domainId <- automationApiHelper.getDomainIdByCommunity(input.communityApiKey)
      specificationIds <- {
        for {
          specificationIds <- PersistenceSchema.specifications
            .filterOpt(domainId)((q, id) => q.domain === id)
            .filter(_.apiKey === input.specificationApiKey)
            .map(x => (x.id, x.domain))
            .result
            .headOption
          _ <- {
            if (specificationIds.isEmpty) {
              throw AutomationApiException(ErrorCodes.API_SPECIFICATION_NOT_FOUND, "No specification found for the provided API keys")
            } else {
              DBIO.successful(())
            }
          }
        } yield specificationIds.get
      }
      // New actors cannot be added to an archived specification.
      specificationArchived <- isSpecificationArchived(specificationIds._1)
      _ <- if (specificationArchived) {
        DBIO.failed(AutomationApiException(ErrorCodes.API_SPECIFICATION_ARCHIVED, "Actors cannot be created for an archived specification"))
      } else {
        DBIO.successful(())
      }
      _ <- ensureActorIdentifierIsUnique(specificationIds._1, input.identifier, None)
      apiKeyToUse <- {
        for {
          generateApiKey <- if (input.apiKey.isEmpty) {
            DBIO.successful(true)
          } else {
            PersistenceSchema.actors.filter(_.apiKey === input.apiKey.get).exists.result
          }
          apiKeyToUse <- if (generateApiKey) {
            DBIO.successful(CryptoUtil.generateApiKey())
          } else {
            DBIO.successful(input.apiKey.get)
          }
        } yield apiKeyToUse
      }
      _ <- {
        createActor(
          Actors(0L, input.identifier, input.name, input.description, input.reportMetadata, Some(input.default.getOrElse(false)), input.hidden.getOrElse(false), input.displayOrder, apiKeyToUse, specificationIds._2, input.archived.getOrElse(false), input.archived.getOrElse(false)),
          specificationIds._1,
          checkApiKeyUniqueness = false,
          None, // documentation not supported via automation API
          None,
          onSuccessCalls,
          translations = input.translations
        )
      }
    } yield apiKeyToUse
    DB.run(dbActionFinalisation(Some(onSuccessCalls), None, action).transactionally)
  }

  def createActor(actor: Actors, specificationId: Long, checkApiKeyUniqueness: Boolean, documentation: Option[String], badges: Option[BadgeInfo], onSuccessCalls: mutable.ListBuffer[() => _], propertyDocumentation: Option[String] = None, translations: FieldTranslations = Map.empty): DBIO[Long] = {
    for {
      replaceApiKey <- if (checkApiKeyUniqueness) {
        PersistenceSchema.actors.filter(_.apiKey === actor.apiKey).exists.result
      } else {
        DBIO.successful(false)
      }
      specificationArchived <- isSpecificationArchived(specificationId)
      savedActorId <- {
        val actorWithArchival = actor.copy(archived = actor.actorArchived || specificationArchived)
        val actorToUse = if (replaceApiKey) actorWithArchival.withApiKey(CryptoUtil.generateApiKey()) else actorWithArchival
        PersistenceSchema.actors.returning(PersistenceSchema.actors.map(_.id)) += actorToUse
      }
      _ <- {
        val actions = new ListBuffer[DBIO[_]]()
        actions += (PersistenceSchema.specificationHasActors += (specificationId, savedActorId))
        if (actor.default.isDefined && actor.default.get) {
          // Ensure no other default actors are defined.
          actions += setOtherActorsAsNonDefault(savedActorId, specificationId)
        }
        DBIO.seq(actions.toList.map(a => a): _*)
      }
      _ <- upsertOrDeleteActorDocumentation(savedActorId, documentation)
      _ <- upsertOrDeleteActorPropertyDocumentation(savedActorId, propertyDocumentation)
      _ <- dataTranslationManager.replaceAction(DataTranslationManager.EntityActor, savedActorId.toString, translations)
      _ <- {
        if (translations.nonEmpty) {
          onSuccessCalls += (() => dataTranslationManager.changed(DataTranslationManager.EntityActor, Some(savedActorId.toString)))
        }
        DBIO.successful(())
      }
      _ <- {
        if (badges.isDefined) {
          onSuccessCalls += (() => updateActorBadges(specificationId, savedActorId, badges.get.forWeb, badges.get.forReport))
        }
        DBIO.successful(())
      }
    } yield savedActorId
  }

  private def updateActorBadges(specId: Long, actorId: Long, badges: Badges, badgesForReport: Badges): Unit = {
    // We can either have no badges or at least the success and other ones.
    if ((!badges.hasSuccess && !badges.hasOther && !badges.hasFailure) || (badges.hasSuccess && badges.hasOther)) {
      updateActorBadgesForCase(specId, actorId, badges, forReport = false)
      updateActorBadgesForCase(specId, actorId, badgesForReport, forReport = true)
    }
  }

  private def updateActorBadgesForCase(specId: Long, actorId: Long, badges: Badges, forReport: Boolean): Unit = {
    // Delete previous or removed files.
    if (!badges.hasSuccess || badges.success.isDefined) {
      repositoryUtils.deleteActorBadge(specId, actorId, TestResultStatus.SUCCESS.toString, forReport)
    }
    if (!badges.hasOther || badges.other.isDefined) {
      repositoryUtils.deleteActorBadge(specId, actorId, TestResultStatus.UNDEFINED.toString, forReport)
    }
    if (!badges.hasFailure || badges.failure.isDefined) {
      repositoryUtils.deleteActorBadge(specId, actorId, TestResultStatus.FAILURE.toString, forReport)
    }
    // Add new files.
    if (badges.success.isDefined) repositoryUtils.setActorBadge(specId, actorId, badges.success.get, TestResultStatus.SUCCESS.toString, forReport)
    if (badges.other.isDefined) repositoryUtils.setActorBadge(specId, actorId, badges.other.get, TestResultStatus.UNDEFINED.toString, forReport)
    if (badges.failure.isDefined) repositoryUtils.setActorBadge(specId, actorId, badges.failure.get, TestResultStatus.FAILURE.toString, forReport)
  }

  def searchActors(domainIds: Option[List[Long]], specificationIds: Option[List[Long]], specificationGroupIds: Option[List[Long]], snapshotId: Option[Long] = None, language: Option[String] = None): Future[List[Actor]] = {
    val query = if (snapshotId.isDefined) {
      PersistenceSchema.conformanceSnapshotResults
        .join(PersistenceSchema.conformanceSnapshotActors).on((q, a) => q.snapshotId === a.snapshotId && q.actorId === a.id)
        .filter(_._1.snapshotId === snapshotId.get)
        .filter(_._2.archived === false)
        .filterOpt(domainIds)((q, ids) => q._1.domainId inSet ids)
        .filterOpt(specificationIds)((q, ids) => q._1.specificationId inSet ids)
        .filterOpt(specificationGroupIds)((q, ids) => q._1.specificationGroupId inSet ids)
        .map(_._2)
        .sortBy(_.actorId.asc)
        .result
        .map { results =>
          results.map { x =>
            new Actor(Actors(x.id, x.actorId, x.name, x.description, x.reportMetadata, None, hidden = false, None, "", -1, x.archived, x.archived), null, null, -1)
          }
        }
    } else {
      PersistenceSchema.actors
        .join(PersistenceSchema.specificationHasActors).on(_.id === _.actorId)
        .join(PersistenceSchema.specifications).on(_._2.specId === _.id)
        .filter(_._1._1.archived === false)
        .filterOpt(domainIds)((q, ids) => q._1._1.domain inSet ids)
        .filterOpt(specificationIds)((q, ids) => q._1._2.specId inSet ids)
        .filterOpt(specificationGroupIds)((q, ids) => q._2.group inSet ids)
        .sortBy(_._1._1.actorId.asc)
        .map(x => (x._1._1, x._1._2.specId))
        .result
        .map { results =>
          results.map { x =>
            new Actor(x._1, null, null, x._2)
          }
        }
    }
    DB.run(query).flatMap(actors => dataTranslationManager.translateActors(actors.toList, snapshotId, language))
  }

  def getActorIdsOfSpecifications(specIds: List[Long]): Future[Map[Long, Set[String]]] = {
    DB.run(
      PersistenceSchema.actors
        .join(PersistenceSchema.specificationHasActors).on(_.id === _.actorId)
        .filter(_._2.specId inSet specIds)
        .map(x => (x._1.actorId, x._2.specId))
        .result
        .map(_.toList)
    ).map { results =>
      val specMap = mutable.Map[Long, mutable.Set[String]]()
      results.foreach { result =>
        var actorIdSet = specMap.get(result._2)
        if (actorIdSet.isEmpty) {
          actorIdSet = Some(mutable.Set[String]())
          specMap += (result._2 -> actorIdSet.get)
        }
        actorIdSet.get += result._1
      }
      // Add empty sets for spec IDs with no results.
      specIds.foreach { specId =>
        if (!specMap.contains(specId)) {
          specMap += (specId -> mutable.Set[String]())
        }
      }
      specMap.iterator.toMap.map(x => (x._1, x._2.toSet))
    }
  }

  def getActorsWithSpecificationId(actorIds: Option[List[Long]], specIds: Option[List[Long]], language: Option[String] = None): Future[List[Actor]] = {
    DB.run(
      PersistenceSchema.actors
        .join(PersistenceSchema.specificationHasActors).on(_.id === _.actorId)
        .filterOpt(actorIds)((q, ids) => q._1.id inSet ids)
        .filterOpt(specIds)((q, ids) => q._2.specId inSet ids)
        .sortBy(_._1.actorId.asc)
        .map(x => (x._1, x._2.specId))
        .result
    ).map { results =>
      results.map(x => new Actor(x._1, null, null, x._2)).toList
    }.flatMap(actors => dataTranslationManager.translateActors(actors, None, language))
  }

  def searchActorsWithSpecificationId(specificationId: Long, page: Long, limit: Long, includeHidden: Boolean, includeArchived: Boolean): Future[SearchResult[Actor]] = {
    val queryBuilder = (forCount: Boolean) => {
      val baseQuery = PersistenceSchema.actors
        .join(PersistenceSchema.specificationHasActors).on(_.id === _.actorId)
        .filter(_._2.specId === specificationId)
        // Archived actors are only considered based on their archived status (not whether they are also hidden).
        .filterOpt(Option.when(!includeArchived)(false))((x, value) => x._1.archived === value)
        .filterOpt(Option.when(!includeHidden)(false))((x, value) => x._1.archived === true || x._1.hidden === value)
        .map(x => (x._1, x._2.specId))
      if (!forCount) {
        baseQuery.sortBy(_._1.actorId.asc)
      } else {
        baseQuery
      }
    }
    DB.run {
      for {
        results <- queryBuilder(false).drop((page - 1) * limit).take(limit).result.map(_.map(x => new Actor(x._1, null, null, x._2)))
        resultCount <- queryBuilder(true).size.result
      } yield SearchResult(results, resultCount)
    }
  }

}
