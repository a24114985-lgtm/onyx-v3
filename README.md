# ONYX
Google Sheet linking: open your Sheet > Extensions > Apps Script, paste, then Deploy > Web app
(Execute as: Me, Access: Anyone). Put the URL in ONYX settings and keep it private.

    function doPost(e) {
      SpreadsheetApp.getActiveSpreadsheet().getSheets()[0]
        .appendRow([new Date(), JSON.parse(e.postData.contents).text]);
      return ContentService.createTextOutput("ok");
    }
