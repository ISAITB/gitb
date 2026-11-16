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

$(document).ready(function() {
    let importFinished = false
    // Handler definitions.
    const fileUploadHandler = function () {
        $("#fileInputControl").trigger("click")
    }
    let contextPath = document.getElementById('ctx-div').textContent;
    // The texts presented by this script are provided by the page (in the user's language).
    const initForm = $("#initForm")
    const submitHandler = function (event) {
        event.preventDefault()
        if (!$("#buttonImport").prop("disabled")) {
            $("#initFormAlerts").html("")
            $("#initDataIcon").addClass("hidden")
            $("#initDataSpinner").removeClass("hidden")
            const dataToSend = new FormData()
            dataToSend.append("file", $("#fileInputControl")[0].files[0])
            dataToSend.append("password", getPasswordField().val())
            $("#buttonImport").prop("disabled", true)
            $("#buttonNoImport").prop("disabled", true)
            $.ajax({
                url: contextPath+"api/initdata",
                type: "POST",
                data: dataToSend,
                enctype: 'multipart/form-data',
                processData: false,
                contentType: false,
                cache: false,
                success: function (e) {
                    importFinished = true
                    $("#initFormAlerts").html($("<div class='alert alert-success fade show alert-dismissible' role='alert'><span></span><button type='button' class='btn-close' data-bs-dismiss='alert'></button></div>"))
                    $("#initFormAlerts span").text(initForm.data("text-success"))
                    $("#initFormAlerts button").attr("aria-label", initForm.data("initForm"))
                    $("#initDataIcon").removeClass("hidden")
                    $("#initDataSpinner").addClass("hidden")
                    $("#buttonNoImport").prop("disabled", false)
                },
                error: function (e) {
                    let message = initForm.data("text-error")
                    if (e && e.responseJSON && e.responseJSON.error_description) {
                        message = e.responseJSON.error_description
                    }
                    $("#initFormAlerts").html($("<div class='alert alert-danger fade show alert-dismissible' role='alert'><span></span><button type='button' class='btn-close' data-bs-dismiss='alert'></button></div>"))
                    $("#initFormAlerts span").text(message)
                    $("#initFormAlerts button").attr("aria-label", initForm.data("text-close"))
                    $("#initDataIcon").removeClass("hidden")
                    $("#initDataSpinner").addClass("hidden")
                    $("#buttonImport").prop("disabled", false)
                    $("#buttonNoImport").prop("disabled", false)
                }
            })
        }
    }
    // Method definitions.
    const getPasswordField = function () {
        if ($("#encryptionPasswordVisible").is(":hidden")) {
            return $("#encryptionPassword")
        } else {
            return $("#encryptionPasswordVisible")
        }
    }
    const checkFormValid = function () {
        let valid = false
        const fileInputControl = $("#fileInputControl")
        if ((fileInputControl.length > 0 && fileInputControl[0].files && fileInputControl[0].files.length > 0) && getPasswordField().val().trim() != "") {
            valid = true
        }
        $("#buttonImport").prop("disabled", importFinished || !valid)
    }
    // Setup of handlers.
    $("#fileInputButton").on("click", fileUploadHandler)
    $("#fileInputText").on("click", fileUploadHandler)
    $("#fileInputControl").on("change", function(e) {
        if (e && e.target && e.target.files && e.target.files.length > 0 && e.target.files[0].name) {
            $("#fileInputText").val(e.target.files[0].name)
        } else {
            $("#fileInputText").val("")
        }
        $("#fileInputText").blur()
        checkFormValid()
    })
    $("#encryptionPassword").on("input", function(e) {
        checkFormValid()
    })
    $("#encryptionPasswordVisible").on("input", function(e) {
        checkFormValid()
    })
    $("#encryptionPasswordCheck").on("change", function(e) {
        if ($("#encryptionPasswordCheck").prop("checked")) {
            $("#encryptionPasswordVisible").val($("#encryptionPassword").val())
            $("#encryptionPasswordVisible").show()
            $("#encryptionPassword").hide()
        } else {
            $("#encryptionPassword").val($("#encryptionPasswordVisible").val())
            $("#encryptionPasswordVisible").hide()
            $("#encryptionPassword").show()
        }
    })
    $("#initForm").on("submit", submitHandler)
    $("#buttonImport").on("click", submitHandler)
    $("#buttonNoImport").on("click", function() {
        $("#sandboxModal").modal("hide")
    })
    const sandboxModal = new bootstrap.Modal('#sandboxModal', {
        backdrop: 'static',
        keyboard: false
    })
    // Initialisation of modal content.
    document.getElementById('sandboxModal').addEventListener('show.bs.modal', event => {
        importFinished = false
        $("[data-toggle='tooltip']").tooltip()
        $("#initDataIcon").removeClass("hidden")
        $("#initDataSpinner").addClass("hidden")
        $("#encryptionPasswordVisible").hide()
        $("#fileInputControl").val("")
        $("#fileInputText").val("")
        checkFormValid()
    })
    // Activation of modal.
    sandboxModal.show()
})
