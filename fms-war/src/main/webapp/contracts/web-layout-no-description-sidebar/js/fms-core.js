/* 
 * To change this license header, choose License Headers in Project Properties.
 * To change this template file, choose Tools | Templates
 * and open the template in the editor.
 */

function falseAndCloseAll() {
    rcSave();
    hideDialods();
}
function justClose() {
    falsechange();
    hideDialods();
}
function hideDialods() {
    PF("wv_are_you_escape").hide();
    PF('crudOperationDialog2').hide();
}
function falsechange() {
    $("#id-status-data-change").val("false");
}
function truechange() {
    $("#id-status-data-change").val("true");
}
function openAnotherPopup() {
    if ($("#id-status-data-change").val() == "true") {
        PF('wv_are_you_escape').show();
    } else {
        PF('crudOperationDialog2').hide();
    }
    return false;
}

var _fmsAjaxCount = 0;
var _fmsAjaxTimer = null;

function fmsAjaxStart() {
    _fmsAjaxCount++;
    if (_fmsAjaxTimer) {
        return;
    }
    _fmsAjaxTimer = setTimeout(function () {
        _fmsAjaxTimer = null;
        if (_fmsAjaxCount > 0) {
            var el = document.getElementById('fms-ajax-progress');
            if (el) {
                el.classList.add('is-active');
            }
        }
    }, 120);
}

function fmsAjaxStop() {
    _fmsAjaxCount = Math.max(0, _fmsAjaxCount - 1);
    if (_fmsAjaxCount === 0) {
        if (_fmsAjaxTimer) {
            clearTimeout(_fmsAjaxTimer);
            _fmsAjaxTimer = null;
        }
        var el = document.getElementById('fms-ajax-progress');
        if (el) {
            el.classList.remove('is-active');
        }
    }
}

(function () {
    function bindAuthAjaxErrorHandler() {
        if (window.jQuery) {
            window.jQuery(document).on('pfAjaxError', function (event, xhr) {
                try {
                    _fmsAjaxCount = 0;
                    fmsAjaxStop();
                } catch (e) {}
                if (xhr && xhr.responseText && xhr.responseText.indexOf('id_page_title') !== -1) {
                    window.location.reload();
                }
            });
        }
    }
    if (document.readyState === 'loading') {
        document.addEventListener('DOMContentLoaded', bindAuthAjaxErrorHandler);
    } else {
        bindAuthAjaxErrorHandler();
    }
})();