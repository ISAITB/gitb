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

import {inject, Component, Input, OnDestroy, OnInit, ChangeDetectionStrategy} from '@angular/core';
import {Constants} from 'src/app/common/constants';
import {ActorInfo} from '../actor-info';
import {StepData} from '../step-data';
import {ReportService} from 'src/app/services/report.service';
import {TestStepReportModalComponent} from '../test-step-report-modal/test-step-report-modal.component';
import {HtmlService} from 'src/app/services/html.service';
import {DiagramEvents} from '../diagram-events';
import {Subscription} from 'rxjs';
import {StepReport} from '../report/step-report';
import {NgbModal} from '@ng-bootstrap/ng-bootstrap';
import {I18nService} from 'src/app/services/i18n.service';

@Component({
    selector: 'app-sequence-diagram-message',
    templateUrl: './sequence-diagram-message.component.html',
    changeDetection: ChangeDetectionStrategy.Eager,
    standalone: false
})
export class SequenceDiagramMessageComponent implements OnInit, OnDestroy {
  private readonly i18n = inject(I18nService)

  @Input() message!: StepData
  @Input() actorInfo!: ActorInfo[]
  @Input() events!: DiagramEvents

  TEST_STATUS = Constants.TEST_STATUS
  depth!: number
  currentIterationIndex: number = -1
  classForMessageFixed!: string
  classForWrapper!: string
  classForReverseOffset!: string
  eventSubscription?: Subscription
  expanded = true
  hoveringTitle = false
  containerMessage = false
  reportableMessage = false

  constructor(
    private readonly reportService: ReportService,
    private readonly modalService: NgbModal,
    private readonly htmlService: HtmlService
  ) { }

  ngOnInit(): void {
    this.depth = this.calculateDepth(this.message)
    this.expanded = this.message.collapsed == undefined || !this.message.collapsed
    this.classForMessageFixed = this.calculateFixedMessageClass()
    this.classForWrapper = 'message-wrapper msg-offset-'+this.message.fromIndex+' '+this.message.type+'-type'
    this.classForReverseOffset = 'reverse-offset-'+this.message.fromIndex
    this.containerMessage = this.message.type == 'loop' || this.message.type == 'decision' || this.message.type == 'flow' || this.message.type == 'group'
    this.reportableMessage = this.message.type == 'exit' || this.message.type == 'verify' || this.message.type == 'process'
    if (this.message.type == 'loop') {
      this.onSequenceChange(false)
      this.eventSubscription = this.events.subscribeToLoopSequenceUpdate((event: {stepId: string}) => {
        if (this.message.sequences != undefined && this.message.id == event.stepId) {
          this.onSequenceChange(true)
        }
      })
    }
    if (this.message?.title == undefined) {
      this.message.title = this.message.type
    }
  }

  ngOnDestroy(): void {
    if (this.eventSubscription != undefined) {
      this.eventSubscription.unsubscribe()
    }
  }

  private onSequenceChange(liveUpdate: boolean) {
    if (this.message.sequences) {
      if (liveUpdate) {
        // Show latest
        this.showLoopIteration(this.message.sequences.length - 1)
      } else {
        // Show first
        if (this.message.sequences[0]) {
          this.showLoopIteration(0)
        }
      }
    } else {
      this.currentIterationIndex = -1
    }
  }

  classForThread(index: number) {
    return 'child-steps thread thread-'+index+' '+this.classForReverseOffset
  }

  classForMessage() {
    let classValue = this.classForMessageFixed!
    if (this.message.status == Constants.TEST_STATUS.PROCESSING) {
      classValue += ' processing'
    } else if (this.message.status == Constants.TEST_STATUS.SKIPPED) {
      classValue += ' skipped'
    } else if (this.message.status == Constants.TEST_STATUS.WAITING) {
      classValue += ' waiting'
    } else if (this.message.status == Constants.TEST_STATUS.ERROR) {
      classValue += ' error'
    } else if (this.message.status == Constants.TEST_STATUS.WARNING) {
      classValue += ' warning'
    } else if (this.message.status == Constants.TEST_STATUS.COMPLETED) {
      classValue += ' completed'
    }
    return classValue
  }

  calculateDepth(message: StepData): number {
    if (message.type == 'loop') {
      let childDepths = message.steps.map((step) => this.calculateDepth(step))
      return (Math.max(...childDepths)!) + 1
    } else if (message.type == 'group') {
      let childDepths = message.steps.map((step) => this.calculateDepth(step))
      return (Math.max(...childDepths)!) + 1
    } else if (message.type == 'decision') {
      let childDepths: number[]
      if (message.else != undefined) {
        childDepths = message.then!.concat(message.else).map((step) => this.calculateDepth(step))
      } else {
        childDepths = message.then!.map((step) => this.calculateDepth(step))
      }
      return (Math.max(...childDepths)!) + 1
    } else if (message.type == 'flow') {
      let childDepths = ((message.threads == undefined)?[]:message.threads.flat()).map((step) => this.calculateDepth(step))
      return (Math.max(...childDepths)!) + 1
    } else if (message.type == 'interact') {
      let childDepths = message.interactions!.map((step) => this.calculateDepth(step))
      return (Math.max(...childDepths)!) + 1
    } else if (message.type == 'instruction' || message.type == 'request') {
      return 1
    } else {
      return 1
    }
  }

  calculateFixedMessageClass() {
    let classValue = 'message span-'+this.message.span+' '
    if (this.message.fromIndex! > this.message.toIndex!) {
      classValue += 'backwards-message'
    } else if (this.message.fromIndex == this.message.toIndex) {
      classValue += 'self-message'
    }
    classValue += ' reverse-offset-'+this.message.span+' depth-'+this.depth+' level-'+this.message.level
    return classValue
  }

  showReport() {
    if (this.message.report != undefined && !this.containerMessage) {
      if (this.message.report.tcInstanceId != undefined && this.message.report.path != undefined && this.message.report.result == undefined) {
        this.reportService.getTestStepReport(this.message.report.tcInstanceId, this.message.report.path)
        .subscribe((report) => {
          this.showTestStepReportModal(report)
        })
      } else {
        this.showTestStepReportModal(this.message.report)
      }
    }
  }

  showTestStepReportModal(report: StepReport) {
    const modal = this.modalService.open(TestStepReportModalComponent, { modalDialogClass: 'modal-lg' })
    const modalInstance = modal.componentInstance as TestStepReportModalComponent
    modalInstance.step = this.message
    modalInstance.report = report
    modalInstance.sessionId = this.message.report!.tcInstanceId!
  }

  showStepDocumentation(documentation: string) {
    this.htmlService.showHtml(this.i18n.t('diagram.stepInformation'), documentation)
  }

  showLoopIteration(iteration: number) {
    this.currentIterationIndex = iteration
  }

  titleClick() {
    this.expanded = !this.expanded
  }

}
