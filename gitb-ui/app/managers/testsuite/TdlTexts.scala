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

package managers.testsuite

import com.gitb.utils.TranslationBundles
import managers.translations.TranslationValidator
import managers.translations.Translations.{FieldTranslations, LanguageTexts}

import scala.collection.mutable
import scala.jdk.OptionConverters._

/**
 * The texts of one translation bundle file declared in a TDL: the base file and the variants per language (the files
 * named like `messages_fr.properties`).
 */
case class BundleTexts(base: Map[String, String], variants: Map[String, Map[String, String]]) {

  /** The texts for a language: the base texts overlaid by those of the language's variant (if there is one). */
  def texts(language: String): Map[String, String] = base ++ variants.getOrElse(language, Map.empty)

}

/**
 * The bundles that apply to a level of a TDL (the test suite, or a test case that extends the bundles of its test suite),
 * as the test engine sees them at runtime: bundles are identified by name, the files declared for a name are merged in
 * declaration order (later ones override earlier ones key by key), and a key that a level does not have is looked up in
 * the bundle of the same name of the parent level.
 *
 * @param declared The files declared at this level (in order) by bundle name.
 * @param parent The bundles of the outer level.
 */
case class TdlBundles(declared: Map[String, List[BundleTexts]], parent: Option[TdlBundles] = None) {

  /** Whether a bundle of the given name is declared at this level or an outer one. */
  def declares(name: String): Boolean = declared.contains(name) || parent.exists(_.declares(name))

  /** The (plain) languages for which there are variant files at this level or an outer one. */
  def languages: Set[String] = {
    declared.values.flatten.flatMap(_.variants.keys).filter(TranslationValidator.isValidLanguage).toSet ++ parent.map(_.languages).getOrElse(Set.empty)
  }

  /** Look up the text of a key of a bundle for a language. */
  def lookup(name: String, key: String, language: String): Option[String] = {
    declared.get(name)
      .flatMap(layers => layers.foldLeft(Map.empty[String, String])((merged, layer) => merged ++ layer.texts(language)).get(key))
      .orElse(parent.flatMap(_.lookup(name, key, language)))
  }

  /**
   * Resolve a value that is a full-value reference to a text of a declared bundle (e.g. `$TXT{greeting}`). The result is
   * empty if the value is anything else. As at runtime a key that does not exist is resolved to itself.
   *
   * @param value The value.
   * @param defaultLanguage The default language, which gives the text to record with the entity itself.
   */
  def resolve(value: String, defaultLanguage: String): Option[ResolvedText] = {
    TranslationBundles.parseReference(value).toScala.filter(reference => declares(reference.name)).map { reference =>
      val base = lookup(reference.name, reference.key, defaultLanguage).getOrElse(reference.key)
      val translations = (languages - defaultLanguage).toList.sorted.flatMap { language =>
        val text = lookup(reference.name, reference.key, language).getOrElse(reference.key)
        // Texts that are not different to the one of the default language are not recorded (it is the fallback anyway).
        if (text != base && text.trim.nonEmpty) Some(language -> text) else None
      }.toMap
      ResolvedText(base, translations)
    }
  }

}

object TdlBundles {

  val empty: TdlBundles = TdlBundles(Map.empty)

}

/**
 * A text resolved from a bundle.
 *
 * @param base The text in the default language.
 * @param translations The texts in the other languages that are different to it.
 */
case class ResolvedText(base: String, translations: LanguageTexts)

/**
 * The texts of an entity that are managed by the TDL (i.e. that are references to bundle texts or localised files).
 *
 * @param translations The texts in the languages other than the default language, per field (fields are as for
 *                     `DataTranslationManager`, with tags in their edit form, i.e. `tagName:[name]`).
 * @param managedFields The fields that are managed by the TDL. Of these all translations are replaced when the entity is
 *                      deployed again (even if there are no translations anymore).
 */
case class TdlTexts(translations: FieldTranslations, managedFields: Set[String]) {

  def isEmpty: Boolean = managedFields.isEmpty

}

object TdlTexts {

  val empty: TdlTexts = TdlTexts(Map.empty, Set.empty)

}

/**
 * The TDL-managed texts of a test suite, its test cases, test case groups, actors and endpoint parameters.
 *
 * @param suite The test suite's texts.
 * @param testCases The test cases' texts by test case identifier.
 * @param groups The test case groups' texts by group identifier.
 * @param actors The actors' texts by actor identifier.
 * @param parameters The endpoint parameters' texts by (actor identifier, endpoint name, parameter key).
 */
case class TestSuiteTdlTexts(suite: TdlTexts,
                             testCases: Map[String, TdlTexts],
                             groups: Map[String, TdlTexts],
                             actors: Map[String, TdlTexts],
                             parameters: Map[(String, String, String), TdlTexts])

object TestSuiteTdlTexts {

  val empty: TestSuiteTdlTexts = TestSuiteTdlTexts(TdlTexts.empty, Map.empty, Map.empty, Map.empty, Map.empty)

}

/**
 * Resolves the texts of one entity as they are read from a TDL, recording which of them are managed by the TDL and their
 * translations.
 */
class TdlTextBuilder(bundles: TdlBundles, defaultLanguage: String) {

  private val translations = mutable.LinkedHashMap[String, LanguageTexts]()
  private val managed = mutable.LinkedHashSet[String]()

  /**
   * Resolve a text.
   *
   * @param field The name of the field the text is for, which is a function of the resolved text in the default language
   *              (for fields that are named after it).
   * @param text The text as defined in the TDL.
   * @return The text to record with the entity (the text itself if it is not a reference to a bundle).
   */
  def resolve(field: String => String, text: String): String = {
    if (text == null) {
      null
    } else {
      bundles.resolve(text, defaultLanguage) match {
        case Some(resolved) =>
          addManaged(field(resolved.base), resolved.translations)
          resolved.base
        case None => text
      }
    }
  }

  def resolve(field: String, text: String): String = resolve((_: String) => field, text)

  def resolve(field: String, text: Option[String]): Option[String] = text.map(resolve(field, _))

  /** Record a field whose text comes from a localised file: the file's texts for the languages that have a variant. */
  def addManaged(field: String, languageTexts: LanguageTexts): Unit = synchronized {
    managed += field
    if (languageTexts.nonEmpty) {
      translations += (field -> languageTexts)
    }
  }

  def build(): TdlTexts = synchronized {
    TdlTexts(translations.toMap, managed.toSet)
  }

}

/**
 * Collects the texts of all entities of a test suite.
 *
 * @param suiteBundles The bundles declared by the test suite.
 * @param defaultLanguage The default language.
 */
class TdlTextCollector(val suiteBundles: TdlBundles, defaultLanguage: String) {

  private val suiteBuilder = new TdlTextBuilder(suiteBundles, defaultLanguage)
  private val testCaseBuilders = mutable.LinkedHashMap[String, TdlTextBuilder]()
  private val groupBuilders = mutable.LinkedHashMap[String, TdlTextBuilder]()
  private val actorBuilders = mutable.LinkedHashMap[String, TdlTextBuilder]()
  private val parameterBuilders = mutable.LinkedHashMap[(String, String, String), TdlTextBuilder]()

  def suite: TdlTextBuilder = suiteBuilder

  /** The builder for a test case, which sees the bundles it declares on top of those of the test suite. */
  def testCase(identifier: String, testCaseBundles: TdlBundles): TdlTextBuilder = synchronized {
    testCaseBuilders.getOrElseUpdate(identifier, new TdlTextBuilder(testCaseBundles, defaultLanguage))
  }

  def group(identifier: String): TdlTextBuilder = synchronized {
    groupBuilders.getOrElseUpdate(identifier, new TdlTextBuilder(suiteBundles, defaultLanguage))
  }

  def actor(identifier: String): TdlTextBuilder = synchronized {
    actorBuilders.getOrElseUpdate(identifier, new TdlTextBuilder(suiteBundles, defaultLanguage))
  }

  def parameter(actorIdentifier: String, endpointName: String, parameterKey: String): TdlTextBuilder = synchronized {
    parameterBuilders.getOrElseUpdate((actorIdentifier, endpointName, parameterKey), new TdlTextBuilder(suiteBundles, defaultLanguage))
  }

  def build(): TestSuiteTdlTexts = synchronized {
    def built[K](builders: mutable.LinkedHashMap[K, TdlTextBuilder]): Map[K, TdlTexts] = {
      builders.view.mapValues(_.build()).filterNot(_._2.isEmpty).toMap
    }
    TestSuiteTdlTexts(suiteBuilder.build(), built(testCaseBuilders), built(groupBuilders), built(actorBuilders), built(parameterBuilders))
  }

}

object TdlTextCollector {

  /** A collector that resolves nothing (the texts of the TDL are used as they are). */
  def disabled(defaultLanguage: String): TdlTextCollector = new TdlTextCollector(TdlBundles.empty, defaultLanguage)

}
