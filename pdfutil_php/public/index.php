<?php
declare(strict_types=1);
header('Cache-Control: no-store');
header('X-Content-Type-Options: nosniff');
header("Content-Security-Policy: default-src 'self'; style-src 'self' 'unsafe-inline'; frame-ancestors 'none'; form-action 'self'");
if (!in_array($_SERVER['REMOTE_ADDR'] ?? '', ['127.0.0.1','::1'], true)) {
    http_response_code(403);
    exit;
}
session_start(['cookie_samesite'=>'Strict','cookie_httponly'=>true]);
$_SESSION['token'] ??= bin2hex(random_bytes(24));
$token = $_SESSION['token'];
session_write_close();
$error = '';
if ($_SERVER['REQUEST_METHOD'] === 'POST') {
    try {
        if (!hash_equals($token, (string)($_POST['token'] ?? ''))) throw new Exception();
        $mode = $_POST['mode'] ?? '';
        $range = $_POST['range'] ?? '';
        $angle = $_POST['angle'] ?? '';
        if (!in_array($mode,['pdf','split','png'],true) || !in_array($angle,['0','90','180','270'],true)
            || !preg_match('/^[0-9 ,\-]{0,512}$/D',$range)) throw new Exception();
        $files = $_FILES['docs'] ?? [];
        $paths = $files['tmp_name'] ?? [];
        if (!$paths || count($paths)>10 || array_sum($files['size'])>20*1024*1024) throw new Exception();
        foreach ($paths as $i=>$path) {
            if ($files['error'][$i] !== UPLOAD_ERR_OK || !is_uploaded_file($path)) throw new Exception();
        }
        $runtime = dirname(__DIR__,2).'/library/build/runtime';
        $cmd = ['java','-Djava.awt.headless=true','-Xmx512m','-cp',$runtime.'/*','pdfutil.Cli',$mode,$range,$angle,...$paths];
        $result = tmpfile();
        $process = proc_open($cmd,[0=>['file','/dev/null','r'],1=>$result,2=>['file','/dev/null','w']],$pipes);
        if (!$process || proc_close($process)!==0 || !fstat($result)['size']) throw new Exception();
        rewind($result);
        header('Content-Type: '.($mode==='pdf'?'application/pdf':'application/zip'));
        header('Content-Disposition: attachment; filename="'.($mode==='pdf'?'result.pdf':'pages.zip').'"');
        fpassthru($result);
        fclose($result);
        exit;
    } catch (Throwable $e) {
        http_response_code(422);
        $error='처리하지 못했습니다. 파일 형식과 크기, 암호 설정, 페이지 범위를 확인하세요.';
    }
}
?>
<!doctype html><html lang="ko"><meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1">
<title>PDF Util · 문서 정리</title>
<style>
*{box-sizing:border-box}body{font:16px -apple-system,BlinkMacSystemFont,sans-serif;color:#172741;background:#f3f6fb;margin:0}
main{max-width:680px;margin:6vh auto;padding:22px}header{display:flex;align-items:center;justify-content:space-between}
strong{font-size:23px;color:#215ed8}small,p{color:#54667e;line-height:1.6}h1{font-size:28px;margin:32px 0 8px}
form{background:white;border:1px solid #e2e8f4;padding:clamp(16px,4vw,32px);border-radius:22px;box-shadow:0 10px 32px #1b375509}
label{display:block;font-weight:600;margin:0 0 18px}input,select,button{font:inherit;color:inherit;padding:14px;width:100%;border:1px solid #dce3ec;border-radius:12px;margin:8px 0;background:#f9fafc}
input[type=file]{padding:24px 12px;border:1px dashed #769ded;background:#f2f7ff}
button{background:#2162df;color:white;cursor:pointer;font-weight:600}button:hover{background:#154ab1}
[role=alert]{color:#b52b25}small{font-weight:400}
</style>
<main><header><strong>PDF Util</strong><small>로컬 웹 버전</small></header>
<h1>문서 정리</h1><p>파일을 선택하고 원하는 순서로 저장하세요.</p>
<?php if ($error): ?><p role="alert"><?=htmlspecialchars($error)?></p><?php endif ?>
<form method="post" enctype="multipart/form-data">
<input type="hidden" name="token" value="<?=$token?>">
<label>작업<select name="mode"><option value="pdf">PDF 합치기 · 페이지 추출 · 사진을 PDF로</option><option value="split">페이지별 PDF 분할 (ZIP)</option><option value="png">페이지별 PNG 변환 (ZIP)</option></select></label>
<label>원본 파일<input type="file" name="docs[]" multiple required accept=".pdf,.png,.jpg,.jpeg"><small>PDF, JPG, PNG   ·   최대 10개, 합계 20 MB</small></label>
<label>페이지 범위<input name="range" placeholder="전체 페이지" maxlength="512"><small>3, 1-2, 3을 입력하면 3쪽, 1쪽, 2쪽, 3쪽 순으로 저장합니다.</small></label>
<label>시계 방향 회전<select name="angle"><?php foreach([0,90,180,270] as $a): ?><option value="<?=$a?>"><?=$a?>°</option><?php endforeach ?></select></label>
<button>결과 다운로드</button></form>
<p><small>이 컴퓨터에서 실행 중인 PHP 서버로 파일을 전송합니다. 작업이 끝나면 임시 파일을 삭제합니다.</small></p></main></html>
