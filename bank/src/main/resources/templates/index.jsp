<%@ page language="java" contentType="text/html; charset=UTF-8" pageEncoding="UTF-8"%>
<!DOCTYPE html>
<html lang="en">
<head>
<meta charset="UTF-8">
<meta name="viewport" content="width=device-width, initial-scale=1.0">
<title>Digital Bank | Banking that works as hard as you do</title>
<meta name="description" content="Digital Bank - modern checking, savings, cards and loans. A demo application for software testing.">
<link rel="icon" type="image/png" href="${pageContext.request.contextPath}/images/favicon.png">
<link rel="preconnect" href="https://fonts.gstatic.com" crossorigin>
<link href="https://fonts.googleapis.com/css2?family=Inter:wght@400;500;600;700;800&display=swap" rel="stylesheet">
<style>
:root{--navy:#0b1f3a;--navy2:#12305a;--primary:#1463ff;--primary-dark:#0b4ad6;--teal:#12b5a6;--text:#0f172a;--muted:#5b6b82;--border:#e5e9f2;--bg:#f4f6fb;}
*{box-sizing:border-box;}
html{scroll-behavior:smooth;}
body{margin:0;font-family:'Inter',-apple-system,BlinkMacSystemFont,'Segoe UI',Roboto,sans-serif;color:var(--text);background:#fff;-webkit-font-smoothing:antialiased;}
a{color:inherit;text-decoration:none;}
.container{max-width:1180px;margin:0 auto;padding:0 24px;}
.btn{display:inline-flex;align-items:center;gap:8px;padding:12px 22px;border-radius:12px;font-weight:600;font-size:15px;transition:all .2s;cursor:pointer;border:none;}
.btn-primary{background:var(--primary);color:#fff;box-shadow:0 8px 20px rgba(20,99,255,.3);}
.btn-primary:hover{background:var(--primary-dark);transform:translateY(-1px);}
.btn-ghost{background:rgba(255,255,255,.1);color:#fff;border:1px solid rgba(255,255,255,.3);}
.btn-ghost:hover{background:rgba(255,255,255,.2);}
.btn-outline{border:1px solid var(--border);color:var(--text);background:#fff;}
.btn-outline:hover{border-color:var(--primary);color:var(--primary);}

/* nav */
nav.top{position:fixed;top:0;left:0;right:0;z-index:1000;transition:background .25s,box-shadow .25s;}
nav.top .inner{display:flex;align-items:center;justify-content:space-between;height:72px;}
nav.top.scrolled{background:rgba(255,255,255,.96);backdrop-filter:blur(10px);box-shadow:0 1px 0 var(--border);}
.logo{display:flex;align-items:center;gap:10px;font-weight:800;font-size:20px;color:#fff;letter-spacing:-.02em;}
.logo-mark{width:34px;height:34px;border-radius:10px;background:linear-gradient(135deg,var(--primary),var(--teal));display:flex;align-items:center;justify-content:center;color:#fff;font-size:16px;}
nav.top.scrolled .logo{color:var(--navy);}
.nav-links{display:flex;gap:28px;align-items:center;}
.nav-links a.link{color:rgba(255,255,255,.85);font-weight:500;font-size:15px;}
nav.top.scrolled .nav-links a.link{color:var(--muted);}
.nav-links a.link:hover{color:#fff;}
nav.top.scrolled .nav-links a.link:hover{color:var(--primary);}
.nav-cta{display:flex;gap:10px;}
nav.top.scrolled .btn-ghost{color:var(--navy);border-color:var(--border);background:#fff;}
.hamburger{display:none;flex-direction:column;gap:5px;cursor:pointer;padding:8px;}
.hamburger span{width:24px;height:2px;background:#fff;border-radius:2px;transition:.3s;}
nav.top.scrolled .hamburger span{background:var(--navy);}
.mobile-menu{position:fixed;top:0;right:-100%;width:80%;max-width:340px;height:100vh;background:#fff;z-index:1100;display:flex;flex-direction:column;padding:90px 28px;gap:22px;box-shadow:-10px 0 30px rgba(0,0,0,.15);transition:right .3s;}
.mobile-menu.active{right:0;}
.mobile-menu a{font-weight:600;font-size:17px;color:var(--navy);}

/* hero */
.hero{position:relative;background:radial-gradient(1200px 600px at 80% -10%,rgba(18,181,166,.35),transparent 60%),linear-gradient(135deg,var(--navy) 0%,var(--navy2) 55%,#163f7a 100%);color:#fff;padding:150px 0 110px;overflow:hidden;}
.hero .grid{display:grid;grid-template-columns:1.1fr .9fr;gap:48px;align-items:center;}
.eyebrow{display:inline-flex;align-items:center;gap:8px;background:rgba(255,255,255,.1);border:1px solid rgba(255,255,255,.2);padding:6px 14px;border-radius:99px;font-size:13px;font-weight:500;margin-bottom:22px;}
.eyebrow .dot{width:8px;height:8px;border-radius:50%;background:var(--teal);box-shadow:0 0 0 4px rgba(18,181,166,.25);}
.hero h1{font-size:clamp(2.4rem,5vw,3.8rem);line-height:1.05;margin:0 0 20px;font-weight:800;letter-spacing:-.03em;}
.hero h1 span{background:linear-gradient(90deg,#7fb2ff,var(--teal));-webkit-background-clip:text;background-clip:text;color:transparent;}
.hero p.lead{font-size:1.15rem;line-height:1.6;color:rgba(255,255,255,.8);max-width:540px;margin:0 0 32px;}
.hero-cta{display:flex;gap:14px;flex-wrap:wrap;}
.hero-trust{display:flex;gap:26px;margin-top:38px;color:rgba(255,255,255,.75);font-size:14px;flex-wrap:wrap;}
.hero-trust b{display:block;color:#fff;font-size:22px;}

/* hero visual */
.visual{position:relative;height:480px;}
.panel{position:absolute;background:#fff;color:var(--text);border-radius:20px;box-shadow:0 30px 60px rgba(0,0,0,.35);}
.panel.main{right:0;top:70px;width:330px;padding:22px;}
.panel .lbl{color:var(--muted);font-size:12px;font-weight:600;text-transform:uppercase;letter-spacing:.06em;}
.panel .big{font-size:30px;font-weight:800;margin:4px 0 16px;letter-spacing:-.02em;}
.panel .row{display:flex;justify-content:space-between;padding:10px 0;border-top:1px solid var(--border);font-size:14px;}
.panel .row .neg{color:#dc2626;font-weight:600;}
.panel .row .pos{color:#16a34a;font-weight:600;}
.bar{height:8px;background:#edf1f7;border-radius:99px;margin-top:8px;overflow:hidden;}
.bar i{display:block;height:100%;width:68%;background:linear-gradient(90deg,var(--primary),var(--teal));border-radius:99px;}
.card-visual{position:absolute;left:-30px;bottom:0;width:300px;height:180px;border-radius:18px;padding:22px;color:#fff;background:linear-gradient(135deg,#1463ff 0%,#0b1f3a 70%);box-shadow:0 30px 60px rgba(0,0,0,.4);transform:rotate(-8deg);}
.card-visual .chip{width:42px;height:30px;border-radius:6px;background:linear-gradient(135deg,#f6d37a,#c9a23f);margin:18px 0 22px;}
.card-visual .num{letter-spacing:3px;font-size:17px;font-weight:600;}
.card-visual .meta{display:flex;justify-content:space-between;margin-top:14px;font-size:12px;opacity:.85;}
.toast{position:absolute;left:0;top:0;background:#fff;color:var(--text);padding:12px 16px;border-radius:14px;box-shadow:0 20px 40px rgba(0,0,0,.3);display:flex;gap:12px;align-items:center;font-size:14px;animation:float 4s ease-in-out infinite;}
.toast .ic{width:34px;height:34px;border-radius:10px;background:#e7f7ee;color:#16a34a;display:flex;align-items:center;justify-content:center;font-weight:800;}
@keyframes float{0%,100%{transform:translateY(0)}50%{transform:translateY(-8px)}}

/* sections */
section.block{padding:96px 0;}
section.alt{background:var(--bg);}
.section-head{text-align:center;max-width:680px;margin:0 auto 56px;}
.section-head .kicker{color:var(--primary);font-weight:700;font-size:13px;letter-spacing:.1em;text-transform:uppercase;}
.section-head h2{font-size:clamp(1.8rem,3.5vw,2.6rem);margin:10px 0 14px;letter-spacing:-.02em;}
.section-head p{color:var(--muted);font-size:1.05rem;line-height:1.6;margin:0;}
.products{display:grid;grid-template-columns:repeat(4,1fr);gap:22px;}
.product{background:#fff;border:1px solid var(--border);border-radius:18px;padding:28px;transition:all .2s;display:flex;flex-direction:column;}
.product:hover{transform:translateY(-4px);box-shadow:0 20px 40px rgba(15,23,42,.08);border-color:transparent;}
.product .ic{width:48px;height:48px;border-radius:14px;background:#e8f0ff;color:var(--primary);display:flex;align-items:center;justify-content:center;font-size:22px;margin-bottom:18px;}
.product h3{margin:0 0 8px;font-size:19px;}
.product p{color:var(--muted);line-height:1.55;margin:0 0 18px;flex:1;}
.product .rate{font-weight:700;color:var(--navy);}
.product .rate small{color:var(--muted);font-weight:500;}
.features{display:grid;grid-template-columns:repeat(3,1fr);gap:28px;}
.feature{display:flex;gap:16px;}
.feature .ic{flex-shrink:0;width:44px;height:44px;border-radius:12px;background:#fff;border:1px solid var(--border);display:flex;align-items:center;justify-content:center;font-size:20px;}
.feature h4{margin:2px 0 6px;font-size:16px;}
.feature p{margin:0;color:var(--muted);line-height:1.55;font-size:15px;}
.rates{max-width:820px;margin:0 auto;background:#fff;border:1px solid var(--border);border-radius:18px;overflow:hidden;}
.rates table{width:100%;border-collapse:collapse;}
.rates th,.rates td{padding:16px 22px;text-align:left;border-bottom:1px solid var(--border);}
.rates th{background:#f8fafc;color:var(--muted);font-size:12px;text-transform:uppercase;letter-spacing:.06em;}
.rates td.r{text-align:right;font-weight:700;color:var(--navy);}
.rates tr:last-child td{border-bottom:none;}
.security{display:grid;grid-template-columns:1fr 1fr;gap:56px;align-items:center;}
.security ul{list-style:none;padding:0;margin:24px 0 0;}
.security li{display:flex;gap:12px;margin-bottom:16px;color:var(--muted);line-height:1.5;}
.security li b{color:var(--text);}
.check{flex-shrink:0;width:24px;height:24px;border-radius:50%;background:#e7f7ee;color:#16a34a;display:flex;align-items:center;justify-content:center;font-size:13px;font-weight:800;}
.security-img{border-radius:24px;min-height:360px;background:linear-gradient(rgba(11,31,58,.15),rgba(11,31,58,.35)),url('https://images.unsplash.com/photo-1563986768609-322da13575f3?auto=format&fit=crop&q=80&w=1400') center/cover;box-shadow:0 30px 60px rgba(15,23,42,.15);}
.cta-band{background:linear-gradient(120deg,var(--primary),#0b4ad6 50%,var(--navy));color:#fff;border-radius:24px;padding:56px;display:flex;justify-content:space-between;align-items:center;gap:24px;flex-wrap:wrap;}
.cta-band h2{margin:0 0 8px;font-size:2rem;letter-spacing:-.02em;}
.cta-band p{margin:0;color:rgba(255,255,255,.8);}
.cta-band .btn-white{background:#fff;color:var(--primary);}
footer{background:var(--navy);color:rgba(255,255,255,.7);padding:64px 0 32px;margin-top:96px;}
footer .cols{display:grid;grid-template-columns:2fr 1fr 1fr 1fr;gap:32px;}
footer h5{color:#fff;font-size:14px;margin:0 0 14px;}
footer a{display:block;margin-bottom:10px;font-size:14px;}
footer a:hover{color:#fff;}
footer .legal{border-top:1px solid rgba(255,255,255,.1);margin-top:40px;padding-top:24px;font-size:13px;display:flex;justify-content:space-between;flex-wrap:wrap;gap:12px;}

/* demo directory modal */
.modal{display:none;position:fixed;z-index:2000;inset:0;background:rgba(11,31,58,.6);backdrop-filter:blur(6px);overflow-y:auto;}
.modal-content{background:#fff;margin:5% auto;padding:36px;width:92%;max-width:900px;border-radius:20px;position:relative;box-shadow:0 30px 60px rgba(0,0,0,.3);}
.modal-close{position:absolute;right:22px;top:16px;cursor:pointer;font-size:2rem;color:#94a3b8;background:none;border:none;}
.demo-grid{display:grid;grid-template-columns:repeat(auto-fit,minmax(240px,1fr));gap:16px;margin-top:24px;}
.demo-card{background:var(--bg);padding:18px 20px;border-radius:14px;border:1px solid var(--border);transition:.2s;}
.demo-card:hover{border-color:var(--primary);transform:translateY(-2px);box-shadow:0 10px 20px rgba(20,99,255,.1);}
.demo-card h3{margin:0 0 6px;color:var(--navy);font-size:16px;}
.demo-card p{margin:0;font-size:14px;color:var(--muted);}
.tomcat-info{grid-column:1/-1;font-size:12px;color:#94a3b8;margin-top:12px;text-align:center;}

@media(max-width:1000px){.hero .grid,.security{grid-template-columns:1fr;}.visual{display:none;}.products{grid-template-columns:repeat(2,1fr);}.features{grid-template-columns:1fr 1fr;}footer .cols{grid-template-columns:1fr 1fr;}}
@media(max-width:768px){.nav-links,.nav-cta{display:none;}.hamburger{display:flex;}.products,.features{grid-template-columns:1fr;}.cta-band{padding:36px;}.hero{padding:120px 0 80px;}}
</style>
</head>
<body>

<nav class="top" id="topNav">
  <div class="container inner">
    <a href="#" class="logo" id="logo"><span class="logo-mark">&#9670;</span>Digital Bank</a>
    <div class="nav-links">
      <a class="link" href="#products" id="nav-products">Products</a>
      <a class="link" href="#rates" id="nav-rates">Rates</a>
      <a class="link" href="#security" id="nav-security">Security</a>
      <a class="link" href="javascript:void(0)" onclick="openModal()" id="nav-demo-directory">Demo Directory</a>
    </div>
    <div class="nav-cta">
      <a href="/bank/login" class="btn btn-ghost" id="nav-login">Login</a>
      <a href="/bank/signup" class="btn btn-primary" id="nav-open-account">Open account</a>
    </div>
    <div class="hamburger" id="hamburger" aria-label="Menu"><span></span><span></span><span></span></div>
  </div>
</nav>

<div class="mobile-menu" id="mobileMenu">
  <a href="/bank/login" id="mobile-login">Login</a>
  <a href="/bank/signup" id="mobile-open-account">Open Account</a>
  <a href="#products" onclick="toggleMobileMenu()">Products</a>
  <a href="#rates" onclick="toggleMobileMenu()">Rates</a>
  <a href="javascript:void(0)" onclick="toggleMobileMenu(); openModal();" id="mobile-demo-directory">Demo Directory</a>
</div>

<header class="hero">
  <div class="container grid">
    <div>
      <div class="eyebrow"><span class="dot"></span>New: instant payments, savings goals &amp; card controls</div>
      <h1>Banking that works <span>as hard as you do.</span></h1>
      <p class="lead">Checking, savings, cards and loans in one secure place. Send money in seconds, set goals that save themselves, and stay in control of every card.</p>
      <div class="hero-cta">
        <a href="/bank/signup" class="btn btn-primary" id="hero-open-account">Open an account &rarr;</a>
        <a href="/bank/login" class="btn btn-ghost" id="hero-login">Login</a>
      </div>
      <div class="hero-trust">
        <div><b>2.02%</b>APY Money Market</div>
        <div><b>$0</b>Monthly fees on checking</div>
        <div><b>24/7</b>Card freeze &amp; controls</div>
      </div>
    </div>
    <div class="visual" aria-hidden="true">
      <div class="panel main">
        <div class="lbl">Total balance</div>
        <div class="big">$24,580.42</div>
        <div class="lbl">Holiday goal</div>
        <div class="bar"><i></i></div>
        <div class="row" style="margin-top:14px;"><span>Coffee Corner</span><span class="neg">-$4.80</span></div>
        <div class="row"><span>Payroll deposit</span><span class="pos">+$3,250.00</span></div>
      </div>
      <div class="card-visual">
        <div style="font-weight:700;">Digital Bank</div>
        <div class="chip"></div>
        <div class="num">&bull;&bull;&bull;&bull; &bull;&bull;&bull;&bull; &bull;&bull;&bull;&bull; 4821</div>
        <div class="meta"><span>J. SMITH</span><span>12/29</span></div>
      </div>
      <div class="toast"><span class="ic">&#10003;</span><div><b>Payment received</b><br><span style="color:var(--muted);">$120.00 from John S.</span></div></div>
    </div>
  </div>
</header>

<section class="block" id="products">
  <div class="container">
    <div class="section-head">
      <div class="kicker">Products</div>
      <h2>Everything you need, nothing you don't</h2>
      <p>Simple, transparent accounts designed for everyday life, plus the tools to plan for what's next.</p>
    </div>
    <div class="products">
      <div class="product" id="product-checking"><div class="ic">&#128179;</div><h3>Checking</h3><p>No monthly fees, instant transfers and a debit card you can freeze in one tap.</p><div class="rate">$25 <small>to open</small></div></div>
      <div class="product" id="product-savings"><div class="ic">&#127919;</div><h3>Savings &amp; Goals</h3><p>Grow your money and track goals like a holiday or a new home with automatic progress.</p><div class="rate">Up to 2.02% <small>APY</small></div></div>
      <div class="product" id="product-cards"><div class="ic">&#128737;</div><h3>Cards</h3><p>Set spend limits, block online or international use and replace a lost card instantly.</p><div class="rate">Real-time <small>controls</small></div></div>
      <div class="product" id="product-loans"><div class="ic">&#127968;</div><h3>Loans</h3><p>Personal, auto and mortgage loans with an instant decision and clear repayment schedules.</p><div class="rate">From 4.21% <small>APR</small></div></div>
    </div>
  </div>
</section>

<section class="block alt">
  <div class="container">
    <div class="section-head">
      <div class="kicker">Online banking</div>
      <h2>Smarter money tools, built in</h2>
      <p>Everything below is live in the Digital Bank app today.</p>
    </div>
    <div class="features">
      <div class="feature"><div class="ic">&#9992;</div><div><h4>Send money instantly</h4><p>Pay friends and family at Digital Bank using just their email address.</p></div></div>
      <div class="feature"><div class="ic">&#128202;</div><div><h4>Budgets &amp; insights</h4><p>See where your money goes by category and get alerts before you overspend.</p></div></div>
      <div class="feature"><div class="ic">&#127881;</div><div><h4>Savings goals</h4><p>Name it, set a target date and watch your progress grow with every contribution.</p></div></div>
      <div class="feature"><div class="ic">&#10052;</div><div><h4>Freeze your card</h4><p>Misplaced your wallet? Freeze and unfreeze cards whenever you need to.</p></div></div>
      <div class="feature"><div class="ic">&#128196;</div><div><h4>Statements on demand</h4><p>Download any month as a CSV or print a clean, bank-grade PDF statement.</p></div></div>
      <div class="feature"><div class="ic">&#9889;</div><div><h4>Instant loan decisions</h4><p>Apply in minutes, see your rate and monthly payment, and get funds in checking.</p></div></div>
    </div>
  </div>
</section>

<section class="block" id="rates">
  <div class="container">
    <div class="section-head">
      <div class="kicker">Today's rates</div>
      <h2>Competitive rates, no surprises</h2>
    </div>
    <div class="rates">
      <table id="rates-table">
        <thead><tr><th>Product</th><th>Minimum to open</th><th style="text-align:right;">Rate</th></tr></thead>
        <tbody>
          <tr><td>Interest Checking</td><td>$25</td><td class="r">0.50% APY</td></tr>
          <tr><td>Savings</td><td>$25</td><td class="r">1.85% APY</td></tr>
          <tr><td>Money Market</td><td>$2,500</td><td class="r">2.02% APY</td></tr>
          <tr><td>Auto Loan</td><td>&mdash;</td><td class="r">from 4.21% APR</td></tr>
          <tr><td>Mortgage</td><td>&mdash;</td><td class="r">from 4.70% APR</td></tr>
        </tbody>
      </table>
    </div>
  </div>
</section>

<section class="block alt" id="security">
  <div class="container security">
    <div>
      <div class="section-head" style="text-align:left;margin:0;">
        <div class="kicker">Security</div>
        <h2>Protected at every step</h2>
        <p>We combine modern security with controls that put you in charge.</p>
      </div>
      <ul>
        <li><span class="check">&#10003;</span><div><b>Encrypted end to end.</b> All sessions use TLS and secure, expiring sign-in.</div></li>
        <li><span class="check">&#10003;</span><div><b>Real-time monitoring.</b> Large and unusual transactions are flagged for review.</div></li>
        <li><span class="check">&#10003;</span><div><b>You're in control.</b> Freeze cards, set limits and review activity anytime.</div></li>
      </ul>
    </div>
    <div class="security-img" role="img" aria-label="Customer using mobile banking"></div>
  </div>
</section>

<section class="block">
  <div class="container">
    <div class="cta-band">
      <div><h2>Open an account in minutes</h2><p>No paperwork, no branch visit, no monthly fees.</p></div>
      <div style="display:flex;gap:12px;flex-wrap:wrap;">
        <a href="/bank/signup" class="btn btn-white" id="cta-open-account">Get started</a>
        <a href="javascript:void(0)" onclick="openModal()" class="btn btn-ghost" id="cta-demo-directory">View demos</a>
      </div>
    </div>
  </div>
</section>

<footer>
  <div class="container">
    <div class="cols">
      <div><div class="logo" style="margin-bottom:14px;"><span class="logo-mark">&#9670;</span>Digital Bank</div><p style="max-width:320px;line-height:1.6;">A sample online banking application used to demonstrate modern development and testing tools.</p></div>
      <div><h5>Banking</h5><a href="#products">Checking</a><a href="#products">Savings</a><a href="#products">Cards</a><a href="#products">Loans</a></div>
      <div><h5>Account</h5><a href="/bank/login">Login</a><a href="/bank/signup">Open account</a></div>
      <div><h5>Demos</h5><a href="javascript:void(0)" onclick="openModal()">Demo Directory</a><a href="https://blazedemo.com">Travel WebSite</a><a href="/query.html">Database Demo</a></div>
    </div>
    <div class="legal"><span>&copy; Digital Bank. Demo application &mdash; not a real financial institution.</span><span>Rates shown are illustrative.</span></div>
  </div>
</footer>

<div id="demoModal" class="modal">
  <div class="modal-content">
    <button class="modal-close" onclick="closeModal()" aria-label="Close">&times;</button>
    <h2 style="color:var(--navy);margin-top:0;">Demo Directory</h2>
    <p style="color:var(--muted);margin:0;">Sample pages and partner sites used for test automation demos.</p>
    <div class="demo-grid">
      <a href="/login-demo.html" class="demo-card"><h3>Secure Demo Portal</h3><p>Sample Demos.</p></a>
      <a href="https://blazedemo.com" class="demo-card"><h3>Travel WebSite</h3><p>Partner Integration: Flight Booking.</p></a>
      <a href="/query.html" class="demo-card"><h3>Database Demo</h3><p>Back-end data tools.</p></a>
      <a href="/guicardexample.html" class="demo-card"><h3>Dashboard</h3><p>Card-based UI overview.</p></a>
      <a href="/nestedtableexample1.html" class="demo-card"><h3>Financial Statement</h3><p>Detailed Ledger and Reporting.</p></a>
      <a href="/nestedtableexample.html" class="demo-card"><h3>Portfolio Dashboard</h3><p>Advanced Asset and Wealth.</p></a>
      <a href="/flow-demo.html" class="demo-card"><h3>Process Flow</h3><p>Process Visualization.</p></a>
      <a href="/sv-user-profile.html" class="demo-card"><h3>SV Query Directory</h3><p>Virtual Service SQL query example.</p></a>
      <a href="/sv-profile.html" class="demo-card"><h3>SV Query Profile</h3><p>SQL Profiling.</p></a>
      <a href="/button-progressbar.html" class="demo-card"><h3>Button Progress Bar</h3><p>Interactive UI component.</p></a>
      <div class="tomcat-info">Server Instance: <%= application.getServerInfo() %></div>
    </div>
  </div>
</div>

<script>
document.addEventListener('DOMContentLoaded', function () {
  var nav = document.getElementById('topNav');
  function onScroll() { nav.classList.toggle('scrolled', window.scrollY > 20); }
  window.addEventListener('scroll', onScroll, { passive: true });
  onScroll();

  var hamburger = document.getElementById('hamburger');
  var mobileMenu = document.getElementById('mobileMenu');
  window.toggleMobileMenu = function () {
    var active = mobileMenu.classList.toggle('active');
    hamburger.children[0].style.transform = active ? 'rotate(45deg) translate(5px,5px)' : 'none';
    hamburger.children[1].style.opacity = active ? '0' : '1';
    hamburger.children[2].style.transform = active ? 'rotate(-45deg) translate(5px,-5px)' : 'none';
  };
  hamburger.addEventListener('click', window.toggleMobileMenu);

  var modal = document.getElementById('demoModal');
  window.openModal = function () { modal.style.display = 'block'; document.body.style.overflow = 'hidden'; };
  window.closeModal = function () { modal.style.display = 'none'; document.body.style.overflow = 'auto'; };
  window.addEventListener('click', function (e) { if (e.target === modal) window.closeModal(); });
  document.addEventListener('keydown', function (e) { if (e.key === 'Escape') window.closeModal(); });
});
</script>

</body>
</html>
