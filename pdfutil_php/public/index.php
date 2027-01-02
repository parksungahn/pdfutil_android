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
// The same catalogue, wording and colours as the apps, limited to what needs no page preview.
$groups = ['organize'=>['정리','#ee6c4d'],'optimize'=>['최적화','#6fa544'],'convert'=>['변환','#c59a0b'],
    'edit'=>['편집·서명','#a8678f'],'secure'=>['보안','#4a78a8']];
$tools = [
    'merge'=>['organize','PDF 합치기','pdf','여러 PDF를 원하는 순서로 하나로 합칩니다.','M4,4h7v7H4z M13,13h7v7h-7z M14,4l-3,3 M7,14v6h6'],
    'split'=>['organize','PDF 분할','split','원하는 쪽수 또는 범위로 나눠 ZIP으로 저장합니다.','M4,4h8v8H4z M12,12h8v8h-8z M15,9l5,-5 M15,4h5v5'],
    'edit'=>['organize','페이지 구성','pdf','페이지를 골라 빼고, 순서를 바꾸고, 복제합니다.','M8,3h11v14H8z M5,7v14h11 M11,8h5 M11,12h5'],
    'rotate'=>['organize','PDF 회전','pdf','선택한 페이지를 90도 단위로 돌립니다.','M19,12a7,7 0,1 1,-2.1,-5 M18,3v5h-5'],
    'compress'=>['optimize','PDF 압축','compress','큰 이미지를 다시 저장해 용량을 줄입니다.','M4,4l6,6 M10,5v5H5 M20,4l-6,6 M14,5v5h5 M4,20l6,-6 M5,14h5v5 M20,20l-6,-6 M19,14h-5v5'],
    'png'=>['convert','PDF → PNG','png','페이지별 이미지를 ZIP으로 저장합니다.','M4,5h16v14H4z M4,17l5,-5l4,4l3,-3l4,4 M15,9h1'],
    'jpg'=>['convert','PDF → JPG','jpg','페이지별 JPG 사진을 ZIP으로 저장합니다.','M4,5h16v14H4z M4,17l5,-5l4,4l3,-3l4,4 M14,9a1.5,1.5 0,1 0,3 0a1.5,1.5 0,1 0,-3 0'],
    'photo'=>['convert','사진 → PDF','pdf','JPG·PNG 사진을 PDF로 만듭니다.','M4,8h4l2,-3h4l2,3h4v11H4z M9,13a3,3 0,1 0,6 0a3,3 0,1 0,-6 0'],
    'watermark'=>['edit','워터마크','watermark','글자를 옅게 덮습니다.','M9,13c2,-3 -1,-4 -1,-7a4,4 0,0 1,8 0c0,3 -3,4 -1,7 M5,13h14v4H5z M5,21h14'],
    'number'=>['edit','페이지 번호','number','모든 쪽에 번호를 차례로 넣습니다.','M6,3h12v18H6z M10,15l1.5,-1.2V19 M9,7h6'],
    'crop'=>['edit','PDF 자르기','crop','상하좌우 여백을 비율로 잘라냅니다.','M7,2v15h15 M2,7h15v15'],
    'protect'=>['secure','PDF 보호','protect','열 때 필요한 암호를 겁니다.','M6,10h12v11H6z M8,10V7a4,4 0,0 1,8 0v3 M12,14v3'],
    'unlock'=>['secure','PDF 잠금해제','pdf','알고 있는 암호를 입력해 암호 없는 파일로 저장합니다.','M6,10h12v11H6z M8,10V7a4,4 0,0 1,7.5,-2 M12,14v3'],
];
$category = $_GET['category'] ?? '';
if (!is_string($category) || !isset($groups[$category])) $category = '';
$selected = (string)($_GET['tool'] ?? '');
$selected = isset($tools[$selected]) ? $selected : '';
$badge = fn(array $t) => '<svg viewBox="0 0 24 24" style="background:'.$groups[$t[0]][1].'"><path d="'.$t[4].'"/></svg>';
if ($_SERVER['REQUEST_METHOD'] === 'POST') {
    try {
        if (!hash_equals($token, (string)($_POST['token'] ?? ''))) throw new Exception();
        if ($selected === '') throw new Exception();
        $mode = $tools[$selected][2];
        $range = $_POST['range'] ?? '';
        $angle = $_POST['angle'] ?? '';
        $password = (string)($_POST['password'] ?? '');
        $text = (string)($_POST['text'] ?? '');
        $level = (string)($_POST['level'] ?? 'medium');
        if (preg_match('/[\r\n]/',$password.$text) || strlen($password)>512 || strlen($text)>512
            || !in_array($level,['medium','small','high'],true)
            || ($selected==='protect' && $password!==($_POST['confirm'] ?? ''))) throw new Exception();
        if (!in_array($angle,['0','90','180','270'],true)
            || !preg_match('/^[0-9 ,\-]{0,512}$/D',$range)) throw new Exception();
        $files = $_FILES['docs'] ?? [];
        $paths = $files['tmp_name'] ?? [];
        if (!$paths || count($paths)>10 || array_sum($files['size'])>20*1024*1024) throw new Exception();
        foreach ($paths as $i=>$path) {
            if ($files['error'][$i] !== UPLOAD_ERR_OK || !is_uploaded_file($path)) throw new Exception();
        }
        if ($mode==='split') {
            $kind=$_POST['splitMode'] ?? 'fixed';
            $chunk=filter_var($_POST['chunk'] ?? '1',FILTER_VALIDATE_INT,['options'=>['min_range'=>1,'max_range'=>10000]]);
            if ($kind==='range' && trim($range)!=='') $text='0';
            elseif ($kind==='fixed' && $chunk!==false) $text=(string)$chunk;
            else throw new Exception();
        }
        $position=(string)($_POST['position'] ?? 'bottom-center');
        if ($mode==='number') {
            $first=filter_var($_POST['start'] ?? '1',FILTER_VALIDATE_INT,['options'=>['min_range'=>0,'max_range'=>1000000]]);
            if (!in_array($position,['bottom-center','bottom-right','bottom-left','top-center','top-right','top-left'],true)
                || $first===false) throw new Exception();
            $text=(string)$first;
        }
        $box='';
        if ($mode==='crop') {
            $margin=[];
            foreach (['left','top','right','bottom'] as $side) {
                $value=filter_var($_POST[$side] ?? '0',FILTER_VALIDATE_INT,['options'=>['min_range'=>0,'max_range'=>45]]);
                if ($value===false) throw new Exception();
                $margin[$side]=$value/100;
            }
            $box=implode(',',[$margin['left'],$margin['top'],1-$margin['right'],1-$margin['bottom']]);
        }
        $runtime = dirname(__DIR__,2).'/library/build/runtime';
        $cmd = ['java','-Djava.awt.headless=true','-Xmx512m','-cp',$runtime.'/*','pdfutil.Cli',$mode,$range,$angle,...$paths];
        $result = tmpfile();
        $process = proc_open($cmd,[0=>['pipe','r'],1=>$result,2=>['file','/dev/null','w']],$pipes);
        if (!$process) throw new Exception();
        // Same order as the engine reads: region, text, stamp, one password per file.
        $region = $mode==='watermark' ? '0.3' : ($mode==='number' ? $position : $box);
        $content = $mode==='protect' ? $password : ($mode==='compress' ? $level : $text);
        $source = $selected==='unlock' ? $password : '';
        fwrite($pipes[0], implode("\n", array_merge([$region,$content,''], array_fill(0,count($paths),$source)))."\n");
        fclose($pipes[0]);
        if (proc_close($process)!==0 || !fstat($result)['size']) throw new Exception();
        rewind($result);
        $zip = in_array($mode,['split','png','jpg'],true);
        header('Content-Type: '.($zip?'application/zip':'application/pdf'));
        header('Content-Disposition: attachment; filename="'.($zip?'pages.zip':'result.pdf').'"');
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
<title>PDF Util</title>
<style>
*{box-sizing:border-box}body{font:16px -apple-system,BlinkMacSystemFont,sans-serif;color:#18253a;background:#f4f6fa;margin:0}
a{color:inherit;text-decoration:none}small,p{color:#576981;line-height:1.6}h1{font-size:28px;margin:6px 0}h2{font-size:15px;color:#576981;margin:24px 0 10px}
main{max-width:1100px;margin:0 auto;padding:24px}
svg{width:42px;height:42px;padding:8px;border-radius:11px;fill:none;stroke:#fff;stroke-width:1.8;stroke-linecap:round;stroke-linejoin:round;flex:none}
.grid{display:grid;grid-template-columns:repeat(auto-fill,minmax(170px,1fr));gap:12px}
.card{display:block;background:#fff;border:1px solid #dde2eb;border-radius:14px;padding:16px}.card:hover{border-color:#2162df}
.card strong{display:block;margin:10px 0 4px}.card small{font-size:13px}
.tool{display:flex;gap:24px;align-items:flex-start}nav{width:200px;background:#fff;border-radius:14px;padding:10px;flex:none}
nav a{display:flex;gap:8px;align-items:center;padding:6px 8px;border-radius:9px;font-size:14px}nav a.on{background:#e9f0ff;color:#2162df}
nav svg{width:24px;height:24px;padding:4px;border-radius:6px}
section{flex:1;min-width:0;max-width:620px}.title{display:flex;gap:12px;align-items:center}
form{background:#fff;border-radius:19px;padding:24px}
label{display:block;font-weight:600;margin:0 0 18px}input,select,button{font:inherit;color:inherit;padding:14px;width:100%;border:1px solid #dce3ec;border-radius:12px;margin:8px 0;background:#f9fafc}
input[type=file]{padding:24px 12px;border:1px dashed #769ded;background:#f2f7ff}
button{background:#2162df;color:#fff;cursor:pointer;font-weight:600}[role=alert]{color:#b52b25}label small{font-weight:400}
.pick{text-align:center}.pick strong{display:block;font-size:22px;margin-bottom:8px}.pick input[type=file]{padding:44px 12px}
form:has(.pick input:invalid) .settings{display:none}
@media(max-width:700px){main{padding:16px}nav{display:none}}
.filters{display:flex;gap:8px;flex-wrap:wrap;margin:18px 0}
.filters a{background:white;padding:11px 18px;border-radius:30px;font-size:14px;font-weight:600}
.filters a[aria-current=true]{background:#2162df;color:white}
form:has(option[value="range"]:checked) .chunk{display:none}
</style>
<main>
<?php if ($selected === ''): ?>
<h1>PDF Util</h1><p>무엇을 할까요? 파일은 이 컴퓨터의 로컬 서버에서만 처리합니다.</p>
<div class="filters" role="group" aria-label="도구 분류">
<a href="?" aria-current="<?=$category===''?'true':'false'?>">전체</a>
<?php foreach ($groups as $key=>$group): ?>
<a href="?category=<?=$key?>" aria-current="<?=$key===$category?'true':'false'?>"><?=$group[0]?></a>
<?php endforeach ?></div>
<?php foreach ($groups as $key=>$group): if ($category!=='' && $key!==$category) continue; ?>
<h2><?=$group[0]?></h2><div class="grid">
<?php foreach ($tools as $id=>$t): if ($t[0]!==$key) continue; ?>
<a class="card" href="?tool=<?=$id?>"><?=$badge($t)?><strong><?=$t[1]?></strong><small><?=$t[3]?></small></a>
<?php endforeach ?></div>
<?php endforeach ?>
<?php else: $t = $tools[$selected]; ?>
<div class="tool">
<nav><a href="?">‹ 홈</a><?php foreach ($tools as $id=>$item): ?><a href="?tool=<?=$id?>"<?=$id===$selected?' class="on"':''?>><?=$badge($item)?><?=$item[1]?></a><?php endforeach ?></nav>
<section><p><a href="?">‹ 홈</a></p><div class="title"><?=$badge($t)?><h1><?=$t[1]?></h1></div><p><?=$t[3]?></p>
<?php if ($error): ?><p role="alert"><?=htmlspecialchars($error)?></p><?php endif ?>
<form method="post" enctype="multipart/form-data">
<input type="hidden" name="token" value="<?=$token?>">
<label class="pick"><strong><?=$selected==='photo'?'사진 선택':'PDF 파일 선택'?></strong><input type="file" name="docs[]" multiple required accept="<?=$selected==='photo'?'.png,.jpg,.jpeg':'.pdf,.png,.jpg,.jpeg'?>"><small>파일을 여기로 끌어다 놓아도 됩니다. 최대 10개, 합계 20 MB</small></label>
<div class="settings">
<?php if ($selected==='unlock'): ?><label>암호<input type="password" name="password" required></label><?php endif ?>
<?php if ($selected==='protect'): ?><label>새 암호 (4자 이상)<input type="password" name="password" minlength="4" required></label><label>암호 다시 입력<input type="password" name="confirm" minlength="4" required></label><?php endif ?>
<?php if ($selected==='watermark'): ?><label>워터마크 글자<input name="text" maxlength="100" required></label><?php endif ?>
<?php if ($selected==='compress'): ?><label>화질<select name="level"><option value="medium">보통</option><option value="small">작게 (화질 낮음)</option><option value="high">고화질</option></select></label><?php endif ?>
<?php if ($selected==='number'): ?><label>위치<select name="position"><option value="bottom-center">아래 가운데</option><option value="bottom-right">아래 오른쪽</option><option value="bottom-left">아래 왼쪽</option><option value="top-center">위 가운데</option><option value="top-right">위 오른쪽</option><option value="top-left">위 왼쪽</option></select></label><label>시작 번호<input type="number" name="start" min="0" max="1000000" value="1"></label><?php endif ?>
<?php if ($selected==='crop'): ?><p>잘라낼 여백(%)입니다. 가려진 부분은 파일에 남습니다.</p><?php foreach(['top'=>'위','bottom'=>'아래','left'=>'왼쪽','right'=>'오른쪽'] as $side=>$name): ?><label><?=$name?><input type="number" name="<?=$side?>" min="0" max="45" value="5"></label><?php endforeach ?><?php endif ?>
<?php if ($selected==='split'): ?>
<label>분할 방식<select name="splitMode"><option value="fixed">쪽수로 나누기</option><option value="range">범위별로 나누기</option></select></label>
<label class="chunk">파일당 쪽수<input type="number" min="1" max="10000" name="chunk" value="1"></label>
<p>범위별로 나눌 때는 1-3, 4-6처럼 입력하세요. 쉼표로 나뉜 각 범위가 PDF 한 개가 됩니다.</p>
<?php endif ?>
<label>페이지 범위<input name="range" placeholder="전체 페이지" maxlength="512"><small>3, 1-2, 3을 입력하면 3쪽, 1쪽, 2쪽, 3쪽 순으로 저장합니다.</small></label>
<label>시계 방향 회전<select name="angle"><?php foreach([0,90,180,270] as $a): ?><option value="<?=$a?>"<?=$selected==='rotate'&&$a===90?' selected':''?>><?=$a?>°</option><?php endforeach ?></select></label>
<button><?=$selected==='split'?'분할한 PDF 다운로드 · ZIP':$t[1].' · 다운로드'?></button></div></form>
<p><small>작업이 끝나면 임시 파일을 삭제합니다.</small></p></section></div>
<?php endif ?>
</main></html>
