var Game = {
    ws: null,
    mySeatIndex: -1,
    myUsername: "",
    players: [],
    isMyTurn: false,
    currentBaseBet: 1,
    isComparing: false,
    hasSeen: false,
    isConnecting: false,
    roundState: 'IDLE',
    lastRoundHands: [],
    activeMenuSeatIdx: -1,

    init: function() {
        window.addEventListener('resize', Game.resizeGame);
        window.addEventListener('orientationchange', Game.resizeGame);

        $(document).on('touchend', '.btn-gold, .btn-action, .btn-quick, .btn-x2, .interaction-btn, .btn-mod-chips, .btn-close, .btn-admin-entry, .btn-chat-open, .btn-chat-send', function(e) { });

        $(document).on('click touchend', function(e) {
            if (!$(e.target).closest('.seat, .interaction-menu').length) {
                $(".interaction-menu").remove();
                Game.activeMenuSeatIdx = -1;
            }
            if ($(e.target).hasClass('chat-layer')) {
                $(".chat-layer").addClass("hidden");
            }
        });

        // ★★★ 修复：生成的 HTML 中已移除 chip-stack-icon ★★★
        var area = $("#seatsArea");
        for(let i=0; i<5; i++) {
            area.append(`
                <div id="visual-seat-${i}" class="seat hidden" onclick="Game.onSeatClick(${i})">
                    <div class="player-info">
                        <div class="avatar">?</div>
                        <div class="seat-name">Wait</div>
                        <div class="seat-balance">
                            <span class="balance-text">0</span>
                        </div>
                        <div class="admin-badge hidden">ADMIN</div> 
                        <div class="badge dealer-badge hidden">庄</div>
                        <div class="badge ready-badge hidden">准备</div>
                        <div class="badge seen-badge hidden">已看牌</div>
                    </div>
                    <div class="hand-cards"></div>
                </div>
            `);
        }

        $(".pot-area").append('<div class="pot-chips-zone"></div>');

        $(".func-section").prepend('<button class="btn-chat-open" onclick="Game.toggleChatInput()">💬</button>');

        $("body").append(`
            <div class="chat-layer hidden">
                <div class="chat-box animate__animated animate__slideInUp">
                    <input type="text" id="chatInput" placeholder="输入消息..." maxlength="20">
                    <button class="btn-chat-send" onclick="Game.sendChat()">发送</button>
                </div>
            </div>
        `);

        setTimeout(Game.resizeGame, 100);
    },

    resizeGame: function() {
        var stage = document.getElementById('gameStage');
        var winW = window.innerWidth;
        var winH = window.innerHeight;
        var designW = 1334;
        var designH = 750;

        var scale = Math.min(winW / designW, winH / designH);
        if (winW / winH > 1.8) scale *= 1.05;

        stage.style.transform = `scale(${scale})`;
        stage.style.left = (winW - designW * scale) / 2 + 'px';
        stage.style.top = (winH - designH * scale) / 2 + 'px';
    },

    connectAndSend: function(authMsg) {
        if(Game.isConnecting) return;
        Game.isConnecting = true;
        var $btn = $(".login-btns button");
        $btn.prop("disabled", true).css("opacity", 0.5);

        try {
            var path = window.location.pathname.substring(0, window.location.pathname.lastIndexOf('/'));
            var protocol = location.protocol === 'https:' ? 'wss://' : 'ws://';
            var url = protocol + location.host + path + "/zjh";

            this.ws = new WebSocket(url);
            this.ws.onopen = function() { Game.send(authMsg); };
            this.ws.onerror = function(e) { alert("连接服务器失败"); Game.resetLoginState(); };
            this.ws.onmessage = this.onMessage;
            this.ws.onclose = () => {
                Game.showToast("与服务器断开连接");
                $("#loginOverlay").fadeIn(); $("#actionBar").addClass("hidden"); $("#btnAdminEntry").addClass("hidden"); $("#adminPanel").addClass("hidden");
                Game.resetLoginState(); Game.resetTable(); Game.players = []; $(".seat").addClass("hidden");
                Game.resizeGame();
            };
        } catch(e) { alert("错误: " + e.message); Game.resetLoginState(); }
    },

    resetLoginState: function() { Game.isConnecting = false; $(".login-btns button").prop("disabled", false).css("opacity", 1); },
    doLogin: function() { var u=$("#username").val(), p=$("#password").val(); if(!u||!p)return alert("请输入账号和密码"); Game.myUsername = u; Game.connectAndSend("auth_login:"+u+":"+p); },
    doRegister: function() { var u=$("#username").val(), p=$("#password").val(); if(!u||!p)return alert("请输入账号和密码"); Game.myUsername = u; Game.connectAndSend("auth_register:"+u+":"+p); },
    send: function(msg) { if(this.ws && this.ws.readyState === WebSocket.OPEN) this.ws.send(msg); },

    openAdminPanel: function() { $("#adminPanel").removeClass("hidden"); Game.refreshAdminList(); },
    closeAdminPanel: function() { $("#adminPanel").addClass("hidden"); },
    refreshAdminList: function() { Game.send("admin_get_list"); },
    modifyChips: function(userId, currentChips) { var newVal = prompt("请输入新的筹码数量:", currentChips); if (newVal !== null && /^\d+$/.test(newVal)) { Game.send("admin_set_chips:" + userId + ":" + newVal); } else if (newVal !== null) { alert("请输入有效的整数"); } },

    onSeatClick: function(visualIdx) {
        var $ui = $(`#visual-seat-${visualIdx}`);
        if ($ui.hasClass("hidden")) return;
        var targetServerIdx = $ui.data("server-idx");
        var targetP = Game.players.find(p => p.index === targetServerIdx);
        if(!targetP) return;

        if(Game.isComparing) {
            if (targetServerIdx === Game.mySeatIndex) return Game.showToast("不能和自己比");
            if(targetP.folded || targetP.lost) return Game.showToast("无效的目标");
            Game.send("action:compare:" + targetServerIdx);
            Game.isComparing = false;
            $(".seat").removeClass("animate__animated animate__headShake");
            return;
        }

        if(targetServerIdx === Game.mySeatIndex) return;

        $(".interaction-menu").remove();
        var menuHtml = `
            <div class="interaction-menu animate__animated animate__fadeInUp">
                <button class="interaction-btn egg" onclick="Game.sendInteraction(${targetServerIdx}, 'egg')">
                    🥚<span class="price-tag">-1</span>
                </button>
                <button class="interaction-btn flower" onclick="Game.sendInteraction(${targetServerIdx}, 'flower')">
                    🌹<span class="price-tag">-1</span>
                </button>
            </div>
        `;
        $ui.append(menuHtml);
        Game.activeMenuSeatIdx = targetServerIdx;
        $(".interaction-menu").on('click', function(e){ e.stopPropagation(); });
    },

    sendInteraction: function(targetIdx, type) { Game.send("action:interact:" + targetIdx + ":" + type); $(".interaction-menu").remove(); },

    toggleChatInput: function() {
        $(".chat-layer").removeClass("hidden");
        $("#chatInput").focus();
    },
    sendChat: function() {
        var txt = $("#chatInput").val().trim();
        if(txt) {
            Game.send("action:chat:" + txt);
            $("#chatInput").val("");
            $(".chat-layer").addClass("hidden");
        }
    },
    showChatBubble: function(seatIdx, msg) {
        var $seat = $(`.seat`).filter(function() { return $(this).data("server-idx") === seatIdx; });
        if($seat.length === 0) return;
        $seat.find(".chat-bubble").remove();
        var $bubble = $(`<div class="chat-bubble">${msg}</div>`);
        $seat.find(".player-info").append($bubble);
        setTimeout(() => { $bubble.fadeOut(500, function(){ $(this).remove(); }); }, 3000);
    },

    onMessage: function(evt) {
        var data = JSON.parse(evt.data);

        if(data.type === "welcome") {
            $("#loginOverlay").fadeOut(); $("#gameTable").removeClass("hidden"); $("#actionBar").removeClass("hidden"); $("#readyArea").removeClass("hidden");
            setTimeout(Game.resizeGame, 500);
            Game.mySeatIndex = data.seatIndex;
            Game.updatePlayers(data.players);
        }
        else if(data.type === "update_players") { Game.updatePlayers(data.players); }
        else if(data.type === "chat") { Game.showChatBubble(data.seatIndex, data.msg); }
        else if(data.type === "game_start") {
            Game.roundState = 'PLAYING'; Game.lastRoundHands = []; Game.cleanTable();
            $("#betInput").val(data.baseBet || 1); $("#potText").text(data.pot); Game.showToast("游戏开始！");

            var $dealerDom = $(`.seat`).filter(function() { return $(this).data("server-idx") === data.dealer; });
            $dealerDom.find(".dealer-badge").removeClass("hidden");

            Game.playDealAnimation();
            setTimeout(() => { Game.playAnteAnimation(data.baseBet || 1); }, 300);

            Game.handleTurn(data.turn, data.baseBet || 1);
        }
        else if(data.type === "turn") { Game.handleTurn(data.seatIndex, data.baseBet); }
        else if(data.type === "see_cards") {
            Game.hasSeen = true; Game.renderMyHand(data.hand);
            if(Game.isMyTurn) Game.enableButtons(true); else Game.enableButtons(false);
        }
        else if(data.type === "player_seen") {
            var $seat = $(`.seat`).filter(function() { return $(this).data("server-idx") === data.seatIndex; });
            $seat.find(".seen-badge").removeClass("hidden");
        }
        else if(data.type === "compare_result") {
            Game.playPKAnimation(data.winner, data.loser);
            setTimeout(() => {
                var $winner = $(`.seat`).filter(function() { return $(this).data("server-idx") === data.winner; });
                var $loser = $(`.seat`).filter(function() { return $(this).data("server-idx") === data.loser; });
                $winner.addClass("animate__animated animate__pulse");
                $loser.css("opacity", 0.5).find(".avatar").text("败");
                Game.showToast("比牌: " + data.winnerName + " 赢了 " + data.loserName);
            }, 1200);
        }
        else if(data.type === "player_fold") {
            var $seat = $(`.seat`).filter(function() { return $(this).data("server-idx") === data.seatIndex; });
            $seat.css("opacity", 0.5).find(".avatar").text("弃");
        }
        else if(data.type === "pot_update") {
            $("#potText").text(data.total);
            Game.flyChip(data.fromSeat, data.amount);
        }
        else if(data.type === "show_all_hands") {
            Game.lastRoundHands = data.data; Game.displayRevealHands(data.data);
        }
        else if(data.type === "game_over") {
            Game.roundState = 'ENDED'; Game.showToast("赢家: " + data.winnerName + " (+" + data.winAmount + ")");
            $("#readyArea").removeClass("hidden"); $("#btnReady").text("准备").prop("disabled", false);
            setTimeout(() => { Game.collectChips(data.winnerIndex); }, 500);
        }
        else if(data.type === "interaction") {
            Game.playInteractionAnim(data.fromSeat, data.toSeat, data.kind);
        }
        else if(data.type === "msg") { Game.showToast(data.content); }
        else if(data.type === "err") { alert(data.msg); Game.resetLoginState(); }
        else if(data.type === "admin_user_list") {
            var tbody = $("#userListBody"); tbody.empty();
            data.data.forEach(u => {
                tbody.append(`<tr><td>${u.id}</td><td>${u.username} ${u.isAdmin?'<span style="color:red">(管)</span>':''}</td><td>${u.chips}</td><td><button class="btn-mod-chips" onclick="Game.modifyChips(${u.id},${u.chips})">修改</button></td></tr>`);
            });
        }
    },

    updatePlayers: function(list) {
        if (Game.myUsername) { var me = list.find(p => p.name === Game.myUsername); if (me) Game.mySeatIndex = me.index; }
        Game.players = list;
        $(".seat").addClass("hidden").removeClass("active-turn").removeClass("pos-0 pos-1 pos-2 pos-3 pos-4").css("opacity", 1);
        if (Game.roundState !== 'ENDED') $(".seat").removeClass("reveal-mode");

        var listSorted = [];
        var myP = list.find(p => p.index === Game.mySeatIndex);
        if (myP && myP.isAdmin) $("#btnAdminEntry").removeClass("hidden"); else $("#btnAdminEntry").addClass("hidden");

        if (myP) {
            var sorted = list.slice().sort((a,b) => a.index - b.index);
            var myIdxInList = sorted.findIndex(p => p.index === Game.mySeatIndex);
            listSorted = sorted.slice(myIdxInList).concat(sorted.slice(0, myIdxInList));
        } else {
            listSorted = list.slice().sort((a,b) => a.index - b.index);
        }

        var count = listSorted.length;
        var tableClass = "layout-" + (count < 2 ? 5 : count);
        $("#seatsArea").removeClass("layout-2 layout-3 layout-4 layout-5").addClass(tableClass);

        listSorted.forEach((p, i) => {
            var $ui = $(`#visual-seat-${i}`);
            $ui.removeClass("hidden").addClass("pos-" + i);
            $ui.data("server-idx", p.index);

            $ui.find(".seat-name").text(p.name);
            $ui.find(".avatar").text(p.name.substring(0,1));
            $ui.find(".balance-text").text(p.balance);
            if(p.isAdmin) $ui.find(".admin-badge").removeClass("hidden"); else $ui.find(".admin-badge").addClass("hidden");
            if(p.index === Game.mySeatIndex) { $("#myBalance").text(p.balance); Game.hasSeen = p.hasSeen; }
            if(p.isReady) $ui.find(".ready-badge").removeClass("hidden"); else $ui.find(".ready-badge").addClass("hidden");
            if(p.hasSeen) $ui.find(".seen-badge").removeClass("hidden"); else $ui.find(".seen-badge").addClass("hidden");
            if (Game.roundState !== 'ENDED') {
                if(p.folded) $ui.css("opacity", 0.6).find(".avatar").text("弃");
                if(p.lost) $ui.css("opacity", 0.6).find(".avatar").text("败");
            }
            if (Game.roundState === 'ENDED' && Game.lastRoundHands.length > 0) {
                var handData = Game.lastRoundHands.find(h => h.seatIndex === p.index);
                if (handData) {
                    $ui.addClass("reveal-mode");
                    var $box = $ui.find(".hand-cards");
                    if ($box.children().length === 0) {
                        $box.empty();
                        handData.hand.forEach(c => {
                            var suit = c.substring(0,1); var val = c.substring(1); var color = (suit=="♥"||suit=="♦") ? "red" : "";
                            $box.append(`<div class="card ${color}">${suit}${val}</div>`);
                        });
                    }
                }
            }
        });
        if(Game.isMyTurn) Game.enableButtons(true);
    },

    playInteractionAnim: function(fromSeatIdx, toSeatIdx, type) {
        var $from = $(`.seat`).filter(function() { return $(this).data("server-idx") === fromSeatIdx; });
        var $to = $(`.seat`).filter(function() { return $(this).data("server-idx") === toSeatIdx; });
        if($from.length === 0 || $to.length === 0) return;
        var startOffset = $from.find(".avatar").offset(); var endOffset = $to.find(".avatar").offset();
        var emoji = type === 'egg' ? '🥚' : '🌹'; var $obj = $(`<div class="flying-obj">${emoji}</div>`);
        $obj.css({top: startOffset.top, left: startOffset.left}); $("body").append($obj);
        $obj.animate({ top: endOffset.top, left: endOffset.left }, 600, 'swing', function() {
            $obj.remove();
            var effectEmoji = type === 'egg' ? '💥' : '💐'; var animName = type === 'egg' ? 'splat' : 'bloom';
            var $effect = $(`<div class="flying-obj" style="font-size:40px; top:${endOffset.top}px; left:${endOffset.left}px;">${effectEmoji}</div>`);
            $effect.css("animation", `${animName} 1s forwards`); $("body").append($effect); setTimeout(() => $effect.remove(), 1000);
        });
    },

    playAnteAnimation: function(amount) {
        Game.players.forEach(p => {
            if (!p.folded && !p.lost) Game.flyChip(p.index, amount);
        });
    },

    playPKAnimation: function(winnerIdx, loserIdx) {
        var winnerName = Game.players.find(p => p.index === winnerIdx).name.substring(0, 1);
        var loserName = Game.players.find(p => p.index === loserIdx).name.substring(0, 1);
        var $overlay = $(`<div class="pk-overlay"><div class="pk-avatar left" style="background:#3498db;">${winnerName}</div><div class="pk-vs">VS</div><div class="pk-avatar right" style="background:#e74c3c;">${loserName}</div></div>`);
        $("body").append($overlay);
        setTimeout(() => { $overlay.fadeOut(200, function() { $(this).remove(); }); }, 1500);
    },

    flyChip: function(fromServerSeat, amount) {
        var startOffset = {top:0, left:0};
        if (fromServerSeat === Game.mySeatIndex) {
            startOffset = $(".my-balance-ui").offset();
        } else {
            var $seat = $(`.seat`).filter(function() { return $(this).data("server-idx") === fromServerSeat; });
            if($seat.length === 0) return;
            // ★ 修复：移除对 chip-stack-icon 的依赖，直接从头像飞出
            startOffset = $seat.find(".avatar").offset();
        }
        if(!startOffset) return;

        var colorClass = "chip-green";
        if(amount >= 50) colorClass = "chip-gold"; else if(amount >= 10) colorClass = "chip-red"; else if(amount >= 5) colorClass = "chip-blue";

        var $chip = $(`<div class="chip-visual ${colorClass}"></div>`);
        $chip.css({top: startOffset.top, left: startOffset.left}); $("body").append($chip);

        var $zone = $(".pot-chips-zone");
        var zoneOffset = $zone.offset();
        var targetLeft = zoneOffset.left + Math.random() * ($zone.width() - 30);
        var targetTop = zoneOffset.top + Math.random() * ($zone.height() - 30);
        var rotation = Math.random() * 360;

        $chip.animate({top: targetTop, left: targetLeft}, 600, 'swing', function() {
            var staticLeft = targetLeft - zoneOffset.left;
            var staticTop = targetTop - zoneOffset.top;
            var $staticChip = $(`<div class="static-chip ${colorClass}" style="left:${staticLeft}px; top:${staticTop}px; transform:rotate(${rotation}deg)"></div>`);
            $zone.append($staticChip);
            $(this).remove();
        });
    },

    collectChips: function(winnerServerIdx) {
        var $zone = $(".pot-chips-zone");
        var $chips = $zone.find(".static-chip");
        if($chips.length === 0) return;

        var endOffset = {top:0, left:0};
        if (winnerServerIdx === Game.mySeatIndex) {
            endOffset = $(".my-balance-ui").offset();
        } else {
            var $seat = $(`.seat`).filter(function() { return $(this).data("server-idx") === winnerServerIdx; });
            if($seat.length === 0) return;
            endOffset = $seat.find(".avatar").offset();
        }

        $chips.each(function(i) {
            var $c = $(this);
            var offset = $c.offset();
            $c.css({ position: 'fixed', top: offset.top, left: offset.left, margin: 0, 'z-index': 2000 }).appendTo("body");
            setTimeout(() => {
                $c.animate({ top: endOffset.top + 30, left: endOffset.left + 30, opacity: 0.5 }, 600, 'swing', function() { $(this).remove(); });
            }, i * 10);
        });
        setTimeout(() => { $(".pot-chips-zone").empty(); $("#potText").text(0); }, 200);
    },

    cleanTable: function() {
        $(".dealer-badge, .seen-badge, .ready-badge").addClass("hidden"); $(".hand-cards").empty();
        $(".seat").css("opacity", 1).removeClass("active-turn reveal-mode");
        $(".pk-overlay").remove(); $(".pot-chips-zone").empty();
        $("#readyArea").addClass("hidden"); $("#btnLook").show(); $("#btnFold").text("弃牌").prop("disabled", true); Game.hasSeen = false;
    },

    handleTurn: function(seatIndex, baseBet) {
        Game.currentBaseBet = baseBet; $(".seat").removeClass("active-turn");
        var $seat = $(`.seat`).filter(function() { return $(this).data("server-idx") === seatIndex; }); $seat.addClass("active-turn");
        if(seatIndex === Game.mySeatIndex) {
            Game.isMyTurn = true; Game.enableButtons(true); Game.showToast("轮到你了");
            var currentVal = parseInt($("#betInput").val()) || 0; if(currentVal < baseBet) $("#betInput").val(baseBet);
        } else { Game.isMyTurn = false; Game.enableButtons(false); }
    },

    renderMyHand: function(cards) {
        var $box = $(".pos-0 .hand-cards"); $box.empty();
        cards.forEach(c => {
            var suit = c.substring(0,1); var val = c.substring(1); var color = (suit=="♥"||suit=="♦") ? "red" : "";
            $box.append(`<div class="card ${color} animate__animated animate__flipInY">${suit}${val}</div>`);
        });
    },

    displayRevealHands: function(handsData) {
        handsData.forEach(item => {
            var $seat = $(`.seat`).filter(function() { return $(this).data("server-idx") === item.seatIndex; });
            $seat.addClass("reveal-mode");
            var $box = $seat.find(".hand-cards"); $box.empty();
            item.hand.forEach(c => {
                var suit = c.substring(0,1); var val = c.substring(1); var color = (suit=="♥"||suit=="♦") ? "red" : "";
                $box.append(`<div class="card ${color} animate__animated animate__flipInY">${suit}${val}</div>`);
            });
        });
    },

    enableButtons: function(enable) {
        if(enable) {
            $("#btnCall").prop("disabled", false); $("#btnCompare").prop("disabled", false);
            if(Game.hasSeen) $("#btnFold").prop("disabled", false).text("弃牌"); else $("#btnFold").prop("disabled", true).text("先看牌");
            if(!Game.hasSeen) $("#btnLook").show(); else $("#btnLook").hide();
        } else {
            $("#btnFold, #btnCall, #btnCompare").prop("disabled", true);
            if(Game.hasSeen) $("#btnFold").text("弃牌");
            if(!Game.hasSeen) $("#btnLook").show(); else $("#btnLook").hide();
        }
    },

    setBet: function(val) { if(!Game.isMyTurn) return; if(val < Game.currentBaseBet) { Game.showToast("最小跟注 " + Game.currentBaseBet); $("#betInput").val(Game.currentBaseBet); return; } $("#betInput").val(val); Game.doCall(); },
    doubleBet: function() { var val = parseInt($("#betInput").val()) || 1; $("#betInput").val(val * 2); },
    validateInput: function() { var val = parseInt($("#betInput").val()); if(val < Game.currentBaseBet) $("#betInput").val(Game.currentBaseBet); },
    doCall: function() { if(!Game.isMyTurn) return; var amount = parseInt($("#betInput").val()); if(amount < Game.currentBaseBet) { alert("不能小于当前底注: " + Game.currentBaseBet); $("#betInput").val(Game.currentBaseBet); return; } Game.send("action:call:" + amount); },
    toggleReady: function() { Game.send("action:ready"); $("#btnReady").text("等待中...").prop("disabled", true); },
    lookCards: function() { Game.send("action:look"); },
    doAction: function(act) { if(Game.isMyTurn) Game.send("action:" + act); },
    startCompareMode: function() { if(!Game.isMyTurn) return; Game.isComparing = true; Game.showToast("请点击一个对手头像"); $(".seat").not(".pos-0").addClass("animate__animated animate__headShake"); },
    playDealAnimation: function() { $(".hand-cards").empty(); $(".seat:not(.hidden) .hand-cards").append('<div class="card card-back"></div><div class="card card-back"></div><div class="card card-back"></div>'); },
    resetTable: function() { $(".dealer-badge, .seen-badge, .ready-badge").addClass("hidden"); $(".hand-cards").empty(); $(".seat").css("opacity", 1).removeClass("active-turn reveal-mode"); $(".pk-overlay").remove(); $(".pot-chips-zone").empty(); $("#readyArea").removeClass("hidden"); $("#btnReady").text("准备").prop("disabled", false); $("#btnLook").show(); $("#btnFold").text("弃牌").prop("disabled", true); Game.hasSeen = false; },
    showToast: function(msg) { $("#toast").text(msg).css("opacity", 1); setTimeout(()=>$("#toast").css("opacity", 0), 2000); }
};

$(document).ready(function() { Game.init(); });