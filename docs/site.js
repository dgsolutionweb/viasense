(() => {
  const calm = matchMedia('(prefers-reduced-motion: reduce)');
  const easing = getComputedStyle(document.documentElement).getPropertyValue('--ease-out').trim();
  const enter = (element, delay = 0, duration = 500) => {
    const frames = { opacity: [.12, 1] };
    if (!calm.matches) frames.transform = ['translateY(24px)', 'none'];
    element.animate(frames, {
      easing, fill: 'backwards', delay: calm.matches ? 0 : delay,
      duration: calm.matches ? 150 : duration
    });
  };

  const menu = document.querySelector('.menu');
  const close = () => menu.setAttribute('aria-expanded', 'false');
  document.addEventListener('click', event => {
    if (menu.contains(event.target)) {
      menu.setAttribute('aria-expanded', menu.getAttribute('aria-expanded') !== 'true');
      if (event.detail && menu.getAttribute('aria-expanded') === 'true') enter(document.querySelector('header nav'), 0, 210);
      if (menu.getAttribute('aria-expanded') === 'true') document.querySelector('header nav a').focus();
    } else close();
  });
  document.addEventListener('keydown', event => {
    if (event.key === 'Escape' && menu.getAttribute('aria-expanded') === 'true') {
      close();
      menu.focus();
    }
  });
  const reveal = () => {
    if (location.hash === '#compilar') document.querySelector('#compilar').open = true;
  };
  reveal();
  window.addEventListener('hashchange', reveal);


  const $ = selector => document.querySelector(selector);
  const all = selector => [...document.querySelectorAll(selector)];
  const clamp = x => Math.max(0, Math.min(1, x));

  // Draw the scales once. Only the lit arcs and needles follow the accelerator.
  function makeDial(selector, max, step, segmented) {
    const svg = $(selector);
    const point = (radius, t) => {
      const rad = (140 + 260 * t) * Math.PI / 180;
      return [130 + radius * Math.cos(rad), 132 + radius * Math.sin(rad)]
        .map(v => v.toFixed(2)).join(' ');
    };
    const arc = (r, a, b) => 'M' + point(r, a) + ' A' + r + ' ' + r + ' 0 ' +
      (b - a > 180 / 260 ? 1 : 0) + ' 1 ' + point(r, b);
    const id = svg.id + '-color';
    const stroke = segmented ? 'stroke-dasharray="1.5 1" stroke-linecap="butt"' : '';
    const scale = arc(112, 0, 1);
    let shapes = `<defs>
      <linearGradient id="${id}" x1="0" x2="1" y1=".8" y2=".1">
        <stop stop-color="#10bba9"/><stop offset=".65" stop-color="var(--cyan)"/><stop offset="1" stop-color="var(--accent)"/>
      </linearGradient>
      <mask id="${id}-mask"><path d="${scale}" stroke="white" stroke-width="14" pathLength="100" ${stroke}/></mask>
    </defs>
    <path d="${scale}" pathLength="100" stroke="#273943" stroke-width="10" ${stroke}/>
    <path d="${scale}" stroke="url(#${id})" stroke-width="10" mask="url(#${id}-mask)" class="lit" pathLength="100" stroke-dasharray="100 100"/>`;
    if (segmented) shapes += `<path d="${arc(112, .8, 1)}" stroke="#31868a" stroke-width="10" pathLength="20" ${stroke}/>`;
    const count = max / step * 5;
    for (let n = 0; n <= count; n++) {
      const t = n / count;
      const major = n % 5 === 0;
      shapes += `<path d="M${point(101, t)} L${point(major ? 93 : 97, t)}" stroke="${major ? '#b4c4d4' : '#475b66'}" stroke-width="1"/>`;
      if (major) {
        const [x, y] = point(80, t).split(' ');
        shapes += `<text x="${x}" y="${y}" dy=".35em">${step * n / 5}</text>`;
      }
    }
    shapes += '<path class="pointer" fill="#fff" d="M130 33l-4-21h8z"/>';
    if (segmented) shapes += '<text x="130" y="209">× 1000</text>';
    svg.innerHTML = shapes;
    const lit = svg.querySelector('.lit');
    const pointer = svg.querySelector('.pointer');
    return value => {
      const t = clamp(value / max);
      lit.setAttribute('stroke-dashoffset', 100 * (1 - t));
      pointer.setAttribute('transform', 'rotate(' + (-130 + 260*t) + ' 130 132)');
    };
  }

  const speed = makeDial('#speed', 200, 20, false);
  const revs = makeDial('#rev', 8, 1, true);
  const pedal = $('#pedal');
  const replay = $('#replay');
  const stage = $('#app');
  const format = new Intl.NumberFormat('pt-BR');
  const graph = $('#signal');
  const shade = $('#shade');
  const rpmLabels = all('#live-rpm,#rpm');
  const km = $('#km'), throttle = $('#throttle'), load = $('#load');
  let current = -1, target = 51, manual = false, frame = 0, lastTime = 0;
  let start = null;
  function draw(percent) {
    const value = Math.round(percent * 10) / 10;
    const rpm = Math.round(790 + value * 38);
    const velocity = Math.round(value * 101 / 51);
    const level = Math.round(value);
    speed(velocity);
    revs(rpm / 1000);
    km.textContent = velocity;
    rpmLabels.forEach(el => el.textContent = format.format(rpm));
    throttle.textContent = level;
    load.textContent = Math.round(24 + value * .76);
    if (!manual) pedal.value = level;
    pedal.style.setProperty('--value', level + '%');
    pedal.setAttribute('aria-valuetext', level + '%, ' + velocity + ' km/h, ' + rpm + ' RPM');
    const line = Array.from({ length: 36 }, (_, n) => {
      const wave = Math.sin((n + value) * .45) * 3 + Math.cos(n * 1.28 + value * .15) * 2;
      return (n === 0 ? 'M' : 'L') + n*3 + ' ' + Math.round(25 - value*.16*(n/36) - (n%12)*.78 + wave);
    }).join('');
    graph.setAttribute('d', line);
    shade.setAttribute('d', line + 'V32H0Z');
  }
  function tick(now) {
    frame = 0;
    if (start !== null) {
      const t = clamp((now - start) / 2300);
      current = t < .6 ? 81 * Math.pow(Math.sin(t / .6 * Math.PI / 2), 2)
        : 81 + (target - 81) * (.5 - .5 * Math.cos((t-.6) / .4 * Math.PI));
      if (t >= 1) start = null;
    } else {
      const dt = Math.min(70, now - lastTime);
      current += (target - current) * (1 - Math.exp(-dt / 125));
      if (Math.abs(target-current) < .12) current = target;
    }
    lastTime = now;
    draw(current);
    if (current !== target || start !== null) frame = requestAnimationFrame(tick);
  }
  function update() {
    if (calm.matches || manual) {
      cancelAnimationFrame(frame);
      frame = 0;
      start = null;
      current = target;
      draw(current);
    } else if (!frame && (current !== target || start !== null)) {
      frame = requestAnimationFrame(tick);
    }
  }
  function run(event) {
    manual = false;
    target = 51;
    start = event.detail && !calm.matches ? performance.now() : null;
    if (start === null) {
      current = target;
      draw(current);
    }
    update();
  }
  pedal.disabled = replay.disabled = false;
  pedal.addEventListener('input', () => {
    manual = true;
    target = Number(pedal.value);
    update();
  });
  replay.addEventListener('click', run);
  calm.addEventListener('change', update);
  if (!calm.matches && !location.hash) start = performance.now();
  current = start === null ? target : 0;
  draw(current);
  update();

  // Contour lines framing the instrument cluster.
  $('.terrain').innerHTML = Array.from({length:30}, (_, n) =>
    `<path d="M-15 ${70+n*11}C180 ${95+n*10} 110 ${335+n*5} 462 ${244+n*7}S980 ${40+n*5} 1170 ${149+n*5}S1330 ${336-n*5} 1460 ${125+n*10}"/>`
  ).join('');

  const screen = $('#screens');
  const shots = all('#screens img');
  const tabs = all('.choices button');
  const articles = all('.chapters article');
  const viewer = $('.viewer');
  const narrow = matchMedia('(max-width:800px)');
  const zoom = $('#zoom');
  const pause = $('#pause');
  let selected = 0, settleTimer;
  function setPaused(paused) {
    clearTimeout(settleTimer);
    pause.classList.toggle('paused', paused);
    pause.title = paused ? 'Retomar troca de telas' : 'Pausar troca de telas';
    pause.setAttribute('aria-label', pause.title);
  }
  pause.addEventListener('click', () => {
    const resume = pause.classList.contains('paused');
    setPaused(!resume);
    if (resume) syncChapter(true);
  });
  viewer.addEventListener('pointerenter', () => clearTimeout(settleTimer));
  viewer.addEventListener('pointerdown', e => {
    if (e.pointerType === 'touch' && !pause.contains(e.target)) setPaused(true);
  });
  const show = (index, instant = false, tracking = false) => {
    if (!tracking) setPaused(true);
    selected = (index + shots.length) % shots.length;
    screen.classList.toggle('switching', !instant);
    screen.classList.toggle('tracking', tracking && !instant);
    if (instant) screen.getAnimations({subtree:true}).forEach(a => a.cancel());
    const label = tabs[selected].textContent;
    $('#shot-label').textContent = '0' + (selected + 1) + ' / 08 · ' + label;
    screen.setAttribute('aria-label', 'Ampliar tela de ' + label);
    shots.forEach((shot, n) => {
      shot.classList.toggle('on', n === selected);
      shot.setAttribute('aria-hidden', n !== selected);
      tabs[n].setAttribute('aria-pressed', n === selected);
    });
    articles.forEach((article, n) => article.classList.toggle('current', n === Math.floor(selected / 2)));
  };
  tabs.forEach((tab, n) => tab.addEventListener('click', e => {
    show(n, !e.detail);
    if (getComputedStyle(viewer).position !== 'sticky') viewer.scrollIntoView({block:'center'});
  }));
  $('#prev').addEventListener('click', e => show(selected - 1, !e.detail));
  $('#next').addEventListener('click', e => show(selected + 1, !e.detail));
  viewer.addEventListener('keydown', e => {
    const step = { ArrowLeft: -1, ArrowRight: 1 }[e.key];
    if (step) { e.preventDefault(); show(selected + step, true); }
  });
  const enlarge = () => {
    const image = zoom.querySelector('img');
    image.src = shots[selected].src;
    image.alt = shots[selected].alt;
    zoom.showModal();
    zoom.querySelector('.pan').scrollLeft = 0;
  };
  let origin = null, swiped = false;
  screen.addEventListener('pointerdown', e => {
    origin = e.isPrimary ? e.clientX : null;
    swiped = false;
  });
  screen.addEventListener('pointerup', e => {
    if (origin === null || Math.abs(e.clientX - origin) < 40) return;
    swiped = true;
    show(selected + (e.clientX < origin ? 1 : -1));
  });
  screen.addEventListener('pointercancel', () => { origin = null; });
  screen.addEventListener('click', e => { if (!e.detail || !swiped) enlarge(); });
  $('#expand').addEventListener('click', enlarge);
  zoom.addEventListener('click', e => { if (e.target !== zoom.querySelector('img')) zoom.close(); });

  // Manual selection stays put until the visitor explicitly resumes tracking.
  function syncChapter(resuming = false) {
    const hovering = matchMedia('(hover: hover) and (pointer: fine)').matches && viewer.matches(':hover');
    if (zoom.open || pause.classList.contains('paused') || (!resuming && hovering)) return;
    const area = $('.chapters').getBoundingClientRect();
    if (area.top > innerHeight || area.bottom < 0 || getComputedStyle(viewer).position !== 'sticky') return;
    const line = narrow.matches ? viewer.getBoundingClientRect().bottom + (innerHeight - viewer.offsetHeight) * .4 : innerHeight * .5;
    let next = 0;
    articles.forEach((article, n) => { if (article.getBoundingClientRect().top < line) next = n; });
    if (Math.floor(selected / 2) !== next) show(next * 2, resuming, true);
  }
  function followPage() {
    const top = stage.getBoundingClientRect().top;
    if (!manual && !calm.matches && top > -stage.offsetHeight && top < innerHeight) {
      const distance = stage.offsetTop;
      target = 51 + 12 * clamp(1 - top / distance);
      update();
    }
  }
  let pending = false;
  const queueScroll = () => {
    clearTimeout(settleTimer);
    if (!pause.classList.contains('paused')) settleTimer = setTimeout(syncChapter, 600);
    if (!pending) requestAnimationFrame(() => { pending = false; followPage(); });
    pending = true;
  };
  addEventListener('scroll', queueScroll, { passive: true });
  addEventListener('resize', queueScroll);
  document.fonts.ready.then(queueScroll);

  // Move the coils, then switch the fault indication on the fixed cylinders.
  const engine = $('.engine');
  const swap = $('#swap');
  let swapped = false;
  function exchange(instant) {
    const finish = () => {
      swapped = !swapped;
      engine.classList.toggle('after', swapped);
      $('#fault').textContent = swapped ? 'P0302' : 'P0301';
      $('#fault-caption').textContent = 'Falha no cilindro ' + (swapped ? '2' : '1');
      $('#explain').textContent = swapped ? 'P0302 · A falha acompanhou a bobina até o cilindro 2.'
        : 'P0301 · A bobina em laranja está no cilindro 1.';
      swap.querySelector('span').textContent = swapped ? 'Voltar à primeira leitura' : 'Ver troca das bobinas';
      swap.disabled = false;
    };
    if (instant || calm.matches) return finish();
    swap.disabled = true;
    const travel = (item, distance, height) => {
      const from = swapped ? distance : 0, to = swapped ? 0 : distance;
      return item.animate([
        { transform:'translate(' + from + 'px,0)' },
        { transform:'translate(' + from + 'px,' + height + 'px)', offset:.26 },
        { transform:'translate(' + to + 'px,' + height + 'px)', offset:.72 },
        { transform:'translate(' + to + 'px,0)' }
      ], {duration:1450, easing:'cubic-bezier(.45,0,.25,1)'}).finished;
    };
    Promise.allSettled([travel($('.faulty'),144,-73),travel($('.good'),-144,-2)]).then(() => {
      finish();
      $('#fault').animate({opacity:[.15,1]}, {duration:240});
    });
  }
  swap.disabled = false;
  swap.addEventListener('click', event => exchange(!event.detail));

  if ('IntersectionObserver' in window) {
    const observer = new IntersectionObserver(entries => {
      let delay = 0;
      for (const {target:item, isIntersecting, intersectionRatio} of entries) {
        if (!isIntersecting || intersectionRatio < .1) continue;
        observer.unobserve(item);
        if (item.getBoundingClientRect().bottom < innerHeight * .15) continue;
        enter(item, delay);
        delay = Math.min(delay + (delay ? 55 : 85), 195);
      }
    }, { threshold:[0,.1] });
    all('h2,.media > div,.evidence,.engine,.chapter-index').forEach(item => observer.observe(item));
  }

  // The same list the app shows. Without it, the link goes on to the releases on GitHub.
  const changelog = $('#changelog');
  const fill = releases => $('.releases').replaceChildren(...releases.map(release => {
    const make = (tag, text) => Object.assign(document.createElement(tag), { textContent: text });
    const article = document.createElement('article');
    const list = document.createElement('ul');
    list.append(...release.changes.map(change => make('li', change)));
    article.append(
      make('p', 'v' + release.version + ' · ' + release.date.split('-').reverse().join('/')),
      make('h3', release.title), list
    );
    return article;
  }));
  all('a.notes').forEach(link => link.addEventListener('click', async event => {
    if (event.metaKey || event.ctrlKey || event.shiftKey) return;
    event.preventDefault();
    try {
      if (!$('.releases').hasChildNodes()) {
        const response = await fetch('changelog.json');
        if (!response.ok) throw new Error(response.status);
        fill(await response.json());
      }
      if (!changelog.open) changelog.showModal();
      $('.releases').scrollTop = 0;
    } catch {
      location.href = link.href;
    }
  }));
  changelog.addEventListener('click', event => {
    if (event.target === changelog || event.target.closest('button')) changelog.close();
  });

  const copy = document.querySelector('#copy');
  let timer;
  copy.addEventListener('click', async () => {
    clearTimeout(timer);
    const cmd = document.querySelector('#cmd');
    try {
      await navigator.clipboard.writeText(cmd.textContent);
      copy.textContent = 'Comandos copiados';
    } catch {
      window.getSelection().selectAllChildren(cmd);
      copy.textContent = 'Copie o texto selecionado';
    }
    timer = setTimeout(() => copy.textContent = 'Copiar comandos', 2400);
  });
})();
