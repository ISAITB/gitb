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

import {inject, AfterViewInit, Component, EventEmitter, Input, OnInit, QueryList, ViewChildren, ChangeDetectionStrategy} from '@angular/core';
import {CodeEditorComponent} from 'src/app/components/code-editor/code-editor.component';
import {AnyContent} from 'src/app/components/diagram/any-content';
import {DataService} from 'src/app/services/data.service';
import {FileData} from 'src/app/types/file-data.type';
import {TempValue} from 'src/app/types/temp-value.type';
import {UserInteraction} from 'src/app/types/user-interaction';
import {UserInteractionInput} from 'src/app/types/user-interaction-input';
import {ValidationState} from '../../types/validation-state';
import {ValueLabel} from '../../types/value-label';
import {Constants} from '../../common/constants';
import {NgbActiveModal, NgbTooltip} from '@ng-bootstrap/ng-bootstrap';
import {Utils} from '../../common/utils';
import {I18nService} from 'src/app/services/i18n.service';

@Component({
    selector: 'app-provide-input-modal',
    templateUrl: './provide-input-modal.component.html',
    styleUrls: ['./provide-input-modal.component.less'],
    changeDetection: ChangeDetectionStrategy.Eager,
    standalone: false
})
export class ProvideInputModalComponent implements OnInit, AfterViewInit {
  private readonly i18n = inject(I18nService)

  @Input() interactions!: UserInteraction[]
  @Input() inputTitle? = this.i18n.t('testExecution.userInteraction')
  @Input() sessionId!: string
  @ViewChildren(CodeEditorComponent) codeMirrors?: QueryList<CodeEditorComponent>
  needsInput = false
  firstCodeIndex:number|undefined
  firstTextIndex:number|undefined
  editorFocus: {[key: string]: boolean} = {}
  validation = new ValidationState()

  constructor(
    private readonly modalRef: NgbActiveModal,
    public readonly dataService: DataService
  ) { }

  ngOnInit(): void {
		let i = 0
    this.needsInput = this.interactionNeedsInput()
		for (let interaction of this.interactions) {
			if (interaction.type == "request") {
        if (interaction.inputType == 'SELECT_SINGLE' || interaction.inputType == 'SELECT_MULTIPLE' || interaction.inputType == 'RADIO_BUTTON' || interaction.inputType == 'CHECKBOX') {
          if (interaction.options != undefined) {
            const optionValues = interaction.options.split(',').map((item) =>
              item.trim()
            )
            let optionLabelValues: string[]
            if (interaction.optionLabels == undefined) {
              optionLabelValues = optionValues
            } else {
              optionLabelValues = interaction.optionLabels!.split(',').map((item) =>
                item.trim()
              )
            }
            interaction.optionData = []
            let j = 0
            for (let optionValue of optionValues) {
              interaction.optionData.push({
                value: optionValue,
                label: optionLabelValues[j]
              })
              j += 1
            }
          }
          // Handle default value(s).
          if (interaction.inputType == 'RADIO_BUTTON') {
            if (interaction.selectedValue == undefined && interaction.default != undefined && interaction.optionData?.some((option) => option.value == interaction.default)) {
              interaction.selectedValue = interaction.default
            }
          } else if (interaction.inputType == 'CHECKBOX') {
            if (this.isLoneCheckbox(interaction)) {
              if (interaction.checked == undefined) {
                interaction.checked = interaction.default?.trim().toLowerCase() == 'true'
              }
            } else if (interaction.selectedValues == undefined) {
              const defaultValues = (interaction.default ?? '').split(',').map((item) => item.trim())
              interaction.selectedValues = interaction.optionData!.map((option) => option.value).filter((value) => defaultValues.includes(value))
            }
          } else if (interaction.default != undefined && interaction.optionData) {
            if (interaction.inputType == 'SELECT_SINGLE') {
              const defaultOption = interaction.optionData.find((option) => {
                return option.value == interaction.default
              })
              if (defaultOption != undefined) {
                interaction.selectedOption = defaultOption
              }
            } else {
              // Multiple select
              const defaultOptions = interaction.default.split(",")
              defaultOptions.forEach((defaultOption) => {
                const matchedOption = interaction.optionData!.find((option) => {
                  return option.value == defaultOption
                })
                if (matchedOption != undefined) {
                  if (interaction.selectedOptions == undefined) {
                    interaction.selectedOptions = []
                  }
                  interaction.selectedOptions.push(matchedOption)
                }
              })
            }
          }
        } else if (interaction.inputType == 'CODE') {
          this.editorFocus['input-'+i] = false
          if (this.firstCodeIndex == undefined && this.isVisible(interaction)) {
            this.firstCodeIndex = i
          }
          this.resetTempValues(interaction, true)
        } else if (interaction.inputType == 'UPLOAD') {
          interaction.reset = new EventEmitter<void>()
          this.resetTempFiles(interaction)
        } else if (interaction.inputType == 'RICH_TEXT') {
          // Not tracked via firstCodeIndex/firstTextIndex - the editor's content is in an iframe and
          // cannot be focused via dataService.focus(id).
          this.resetTempValues(interaction, true)
        } else {
          // Basic text inputs (secret, text, multiline)
          if (this.firstTextIndex == undefined && this.isVisible(interaction)) {
            this.firstTextIndex = i
          }
          this.resetTempValues(interaction, true)
        }
      }
			i += 1
    }
  }

  /**
   * Determines whether an interaction is currently applicable, i.e. whether its dependency (if any) on another
   * request's value is currently satisfied. Interactions without a dependency are always applicable. The comparison
   * mirrors the engine's rules: an exact match against the dependency's current value, except for SELECT_MULTIPLE
   * targets where any one of the currently selected values may match.
   */
  isVisible(interaction: UserInteraction): boolean {
    if (interaction.dependsOn == undefined) {
      return true
    }
    const target = this.interactions.find((candidate) => candidate.id == interaction.dependsOn)
    if (target == undefined) {
      return true
    }
    if (target.inputType == 'CHECKBOX') {
      if (this.isLoneCheckbox(target)) {
        return (target.checked == true) == (interaction.dependsOnValue?.trim().toLowerCase() == 'true')
      }
      return target.selectedValues?.some((value) => value == interaction.dependsOnValue) ?? false
    } else if (target.inputType == 'RADIO_BUTTON') {
      return target.selectedValue == interaction.dependsOnValue
    } else if (target.inputType == 'SELECT_MULTIPLE') {
      return target.selectedOptions?.some((option) => option.value == interaction.dependsOnValue) ?? false
    } else if (target.inputType == 'SELECT_SINGLE') {
      return target.selectedOption?.value == interaction.dependsOnValue
    } else if (target.tempValues != undefined) {
      return target.tempValues.some((value) => value.data == interaction.dependsOnValue)
    } else {
      return false
    }
  }

  /**
   * A checkbox without options, the value of which is whether it was checked.
   */
  protected isLoneCheckbox(interaction: UserInteraction): boolean {
    return interaction.inputType == 'CHECKBOX' && interaction.options == undefined
  }

  protected isChoiceGroup(interaction: UserInteraction): boolean {
    return interaction.inputType == 'RADIO_BUTTON' || interaction.inputType == 'CHECKBOX'
  }

  ngAfterViewInit(): void {
    this.waitUntilControlsAreAvailable()
  }

  waitUntilControlsAreAvailable(retries = 10) {
    if (this.codeMirrors) {
      const ready = this.codeMirrors.toArray().every(codeMirror => codeMirror.view)
      if (ready) {
        this.initialiseControls()
      } else if (retries > 0) {
        setTimeout(() => this.waitUntilControlsAreAvailable(retries - 1), 50);
      } else {
        console.warn("Unable to initialise editors")
      }
    }
  }

  private initialiseControls() {
    if (this.codeMirrors) {
      // Refresh dimensions.
      this.codeMirrors.forEach((codeMirror) => codeMirror.refresh())
      // Set editor values.
      this.interactions.forEach((interaction, index) => {
        if (interaction.type == "request" && interaction.inputType == "CODE") {
          interaction.tempValues.forEach((value, valueIndex) => {
            if (value.data != undefined && value.data.length > 0) {
              this.codeEditorForName(this.controlName(index, valueIndex))?.setValue(value.data)
            }
          })
        }
      })
    }
    // Focus.
    if (this.firstCodeIndex != undefined && this.firstTextIndex != undefined) {
      if (this.firstCodeIndex < this.firstTextIndex) {
        this.codeEditorForName('input-'+this.firstCodeIndex)?.focus()
      } else {
        this.dataService.focus('input-'+this.firstTextIndex)
      }
    } else if (this.firstCodeIndex != undefined) {
      this.codeEditorForName('input-'+this.firstCodeIndex)?.focus()
    } else if (this.firstTextIndex != undefined) {
      this.dataService.focus('input-'+this.firstTextIndex)
    }
  }

  instructionAsAnyContent(instruction: UserInteraction): AnyContent {
    return {
      name: instruction.desc,
      value: instruction.value,
      valueToUse: instruction.value,
      embeddingMethod: (instruction.variableType == 'binary' || instruction.variableType == 'schema' || instruction.variableType == 'object') ? 'BASE64' : 'STRING',
      mimeType: instruction.mimeType,
      metadata: instruction.metadata
    }
  }

  compareValueLabels(v1: ValueLabel|undefined, v2: ValueLabel|undefined): boolean {
    return v1?.value === v2?.value;
  }

  private codeEditorForName(editorName: string) {
    if (this.codeMirrors) {
      for (let codeMirror of this.codeMirrors) {
        if (editorName == codeMirror.name) {
          return codeMirror
        }
      }
    }
    return undefined
  }

  codeEditorFocus(focused: boolean, editorName: string) {
    this.editorFocus[editorName] = focused
  }

  reset() {
    this.validation.clearErrors()
    let index = 0
    for (let interaction of this.interactions) {
      if (interaction.inputType != 'SELECT_SINGLE' && interaction.inputType != 'SELECT_MULTIPLE' && interaction.inputType != 'UPLOAD' && !this.isChoiceGroup(interaction)) {
        // Text inputs, code editors and rich text editors - cleared to a single empty value.
        this.resetTempValues(interaction, false)
      }
      if (interaction.reset) {
        interaction.reset.emit()
      }
      delete interaction.selectedOption
      delete interaction.selectedOptions
      delete interaction.selectedValue
      delete interaction.selectedValues
      delete interaction.checked
      delete interaction.file
      this.resetTempFiles(interaction)
      index += 1
    }
  }

  minimise() {
    this.modalRef.dismiss()
  }

  close() {
    this.modalRef.close([])
  }

  submit() {
    this.validation.clearErrors()
    const inputs:UserInteractionInput[] = []
    let inputsValid = true
    let index = 0
    for (let interaction of this.interactions) {
      if (interaction.type == "request") {
        const inputData: Partial<UserInteractionInput> = {
          id: interaction.id,
          name: interaction.name,
          type: interaction.variableType,
          embeddingMethod: interaction.contentType
        }
        if (interaction.inputType == 'RADIO_BUTTON') {
          inputData.value = interaction.selectedValue
        } else if (interaction.inputType == 'CHECKBOX') {
          if (this.isLoneCheckbox(interaction)) {
            inputData.value = String(interaction.checked == true)
          } else if (interaction.selectedValues != undefined && interaction.selectedValues.length > 0) {
            inputData.value = interaction.selectedValues.join()
          }
        } else if (interaction.optionData != undefined) {
          if (interaction.multiple) {
            if (interaction.selectedOptions) {
              const values = interaction.selectedOptions.map((item) => { return item.value })
              inputData.value = values.join()
            }
          } else {
            if (interaction.selectedOption != undefined) {
              inputData.value = interaction.selectedOption!.value
            }
          }
        } else if (interaction.optionData == undefined) {
          if (interaction.tempValues != undefined) {
            if (interaction.multiple) {
              const values = interaction.tempValues.map((value) => value.data).filter((value) => this.hasValue(interaction, value)) as string[]
              inputData.values = values.length > 0 ? values : undefined
            } else {
              inputData.value = interaction.tempValues[0].data
            }
          } else if (interaction.tempFiles != undefined) {
            inputData.file = interaction.tempFiles.filter((file: Partial<FileData>) => { return file.file != undefined }).map((file: Partial<FileData>) => { return file.file! })
            if (inputData.file!.length == 0) {
              inputData.file = undefined
            }
          }
        }
        // A checkbox without options needs to be checked to count as a provided value (e.g. a consent).
        const hasValue = this.isLoneCheckbox(interaction) ? (inputData.value == 'true') : (this.hasValue(interaction, inputData.value) || inputData.values != undefined || inputData.file != undefined)
        const inputValid = !interaction.required || hasValue || !this.isVisible(interaction)
        if (!inputValid) {
          inputsValid = false
          this.validation.apply("input_"+index, this.i18n.t('testExecution.inputRequired'))
        }
        inputs.push(inputData as UserInteractionInput)
      }
      index += 1
    }
    if (inputsValid) {
      this.modalRef.close(inputs)
    }
  }

  protected hasValue(interaction: UserInteraction, value: string|undefined): boolean {
    if (interaction.inputType == 'RICH_TEXT') {
      return Utils.hasRichTextContent(value)
    }
    return value != undefined && value.trim().length > 0
  }

  controlName(index: number, valueIndex: number): string {
    return 'input-'+index+(valueIndex == 0 ? '' : '-'+valueIndex)
  }

  resetTempValues(request: UserInteraction, withDefault: boolean) {
    // Code and rich text editors don't reflect an undefined model value so these start with an empty string.
    const emptyValue = (request.inputType == 'CODE' || request.inputType == 'RICH_TEXT') ? '' : undefined
    request.tempValues = [{ uuid: crypto.randomUUID(), data: (withDefault && request.default != undefined) ? request.default : emptyValue }]
  }

  addTempValue(request: UserInteraction, index: number) {
    const editor = request.inputType == 'CODE' || request.inputType == 'RICH_TEXT'
    request.tempValues.push({ uuid: crypto.randomUUID(), data: editor ? '' : undefined, focus: editor })
    if (!editor) {
      // Focus the new control once it is rendered (editors are focused once they are loaded).
      this.dataService.focus(this.controlName(index, request.tempValues.length - 1))
    }
  }

  onValueRemove(request: UserInteraction, index: number, pop?: NgbTooltip) {
    Utils.dismissTooltip(pop)
    request.tempValues.splice(index, 1)
    if (request.tempValues.length == 0) {
      this.resetTempValues(request, false)
    }
  }

  resetTempFiles(request: UserInteraction) {
    request.tempFiles = [{ uuid: crypto.randomUUID()}]
  }

  addTempFile(request: UserInteraction) {
    if (request.tempFiles == undefined) {
      this.resetTempFiles(request)
    } else {
      request.tempFiles.push({ uuid: crypto.randomUUID()})
    }
  }

  onFileSelect(request: UserInteraction, index: number, file: FileData) {
    request.tempFiles[index] = file
  }

  onFileRemove(request: UserInteraction, index: number, pop?: NgbTooltip) {
    Utils.dismissTooltip(pop)
    request.tempFiles.splice(index, 1);
    if (request.tempFiles.length == 0) {
      this.addTempFile(request);
    }
  }

  private interactionNeedsInput() {
    for (let interaction of this.interactions) {
      if (interaction.type == "request") {
        return true
      }
    }
    return false
  }

  editorInitialized(editor: CodeEditorComponent, interaction: UserInteraction, value?: TempValue) {
    if (value?.focus) {
      delete value.focus
      editor.focus()
    }
    if (interaction.size != undefined && interaction.size > 0) {
      let sizeToSet = interaction.size
      if (sizeToSet < 30) {
        sizeToSet = 30
      }
      // Minimum height is 50px.
      editor.setHeight(sizeToSet)
    }
  }

  /**
   * The rich text editor's height in pixels, based on the request's 'size'. Returns undefined (so
   * app-editor falls back to its own 300px default) when no size is set - mirrors editorInitialized()'s
   * treatment of 'size' for the code editor, clamped to the editor's own min_height (100).
   */
  editorHeight(interaction: UserInteraction): number|undefined {
    if (interaction.size == undefined) {
      return undefined
    }
    return Math.max(interaction.size, 100)
  }

  protected readonly Constants = Constants;
}
