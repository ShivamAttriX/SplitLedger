(function(){
  'use strict';
  var match=window.location.pathname.match(/^\/invite\/([a-f0-9]{32})\/?$/);
  if(!match){
    document.getElementById('title').textContent='Good times. Shared fairly.';
    document.getElementById('description').textContent='Get SplitLedger to share expenses with your personal circle. Have an invitation? Open the link your friend sent you.';
    return;
  }
  var id=match[1],open=document.getElementById('open-app');
  open.href='splitledger://invite/'+id;open.hidden=false;
  document.getElementById('code-panel').hidden=false;
  document.getElementById('invite-code').textContent=id;
  document.getElementById('copy-code').addEventListener('click',function(){
    var status=document.getElementById('copy-status');
    function manual(){
      var range=document.createRange();range.selectNodeContents(document.getElementById('invite-code'));
      var selection=window.getSelection();selection.removeAllRanges();selection.addRange(range);
      status.textContent='Select and copy the code above, then paste it in SplitLedger.';
    }
    if(navigator.clipboard&&navigator.clipboard.writeText){
      navigator.clipboard.writeText(id).then(function(){status.textContent='Copied. Paste it into Friends in the app.';},manual);
    }else manual();
  });
})();
