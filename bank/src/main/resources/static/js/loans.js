/* Loan application page: product selection, live amortization calculator and DTI estimate. */
(function ($) {
	'use strict';

	var fx = window.dbMoney || { rate: 1, convert: function (v) { return Number(v); }, nice: function (v) { return Number(v); },
		formatLocal: function (n) { return '$' + Number(n).toLocaleString('en-US', { minimumFractionDigits: 2, maximumFractionDigits: 2 }); } };
	// Product limits are defined in USD; the user enters amounts in their display currency
	var products = (window.LOAN_PRODUCTS || []).map(function (p) {
		return $.extend({}, p, {
			minAmount: Math.ceil(fx.convert(p.minAmount)),
			maxAmount: Math.floor(fx.convert(p.maxAmount)),
			defaultAmount: fx.nice(p.defaultAmount)
		});
	});
	var REVIEW_AMOUNT = fx.convert(250000);
	var fmt = function (n) { return fx.formatLocal(n); };

	function monthlyPayment(principal, annualRate, months) {
		if (!(principal > 0) || !(months > 0)) return 0;
		var r = annualRate / 1200;
		if (r === 0) return principal / months;
		var f = Math.pow(1 + r, months);
		return Math.round(principal * r * f / (f - 1) * 100) / 100;
	}

	function current() {
		var code = $('input[name=loanType]:checked').val();
		for (var i = 0; i < products.length; i++) if (products[i].code === code) return products[i];
		return products[0];
	}

	function syncProduct(resetValues, keepValues) {
		var p = current();
		if (!p) return;
		$('.dbl-product').removeClass('selected');
		$('input[name=loanType]:checked').closest('.dbl-product').addClass('selected');

		var $amt = $('#loan-amount'), $term = $('#loan-term');
		$amt.attr({ min: p.minAmount, max: p.maxAmount });
		$term.attr({ min: p.minTerm, max: p.maxTerm });
		$('#loan-amount-range').attr({ min: p.minAmount, max: p.maxAmount, step: p.maxAmount > 200000 ? 5000 : 500 });
		$('#loan-term-range').attr({ min: p.minTerm, max: p.maxTerm, step: p.maxTerm >= 120 ? 12 : 1 });
		$('#loan-amount-hint').text(p.name + ': ' + fmt(p.minAmount).replace('.00', '') + ' to ' + fmt(p.maxAmount).replace('.00', ''));
		$('#loan-term-hint').text(p.minTerm + ' to ' + p.maxTerm + ' months');

		var a = parseFloat($amt.val()), t = parseInt($term.val(), 10);
		if (!keepValues && (resetValues || !(a >= p.minAmount && a <= p.maxAmount))) $amt.val(p.defaultAmount);
		if (!keepValues && (resetValues || !(t >= p.minTerm && t <= p.maxTerm))) $term.val(p.defaultTerm);
		$('#loan-amount-range').val($amt.val());
		$('#loan-term-range').val($term.val());
		recalc();
	}

	function recalc() {
		var p = current();
		if (!p) return;
		var amount = parseFloat($('#loan-amount').val());
		var term = parseInt($('#loan-term').val(), 10);
		var valid = amount >= p.minAmount && amount <= p.maxAmount && term >= p.minTerm && term <= p.maxTerm;
		$('#calc-rate').text(p.rate.toFixed(2) + '%');
		$('#loan-amount').toggleClass('is-invalid', !!$('#loan-amount').val() && !(amount >= p.minAmount && amount <= p.maxAmount));
		$('#loan-term').toggleClass('is-invalid', !!$('#loan-term').val() && !(term >= p.minTerm && term <= p.maxTerm));
		if (!valid) {
			$('#calc-monthly-payment, #calc-total-interest, #calc-total-cost, #calc-dti').text('—');
			$('#calc-dti-note').text('Enter an amount and term within the product limits.').attr('class', 'dbl-calc-note');
			return;
		}
		var pay = monthlyPayment(amount, p.rate, term);
		var total = pay * term;
		$('#calc-monthly-payment').text(fmt(pay));
		$('#calc-total-interest').text(fmt(Math.max(0, total - amount)));
		$('#calc-total-cost').text(fmt(total));

		var income = parseFloat($('#loan-income').val());
		var debts = parseFloat($('#loan-debts').val()) || 0;
		var $note = $('#calc-dti-note');
		if (income > 0) {
			var dti = (debts + pay) / (income / 12) * 100;
			$('#calc-dti').text(dti.toFixed(1) + '%');
			if (dti > 45) $note.text('Above 45% - this application is likely to be declined. Try a smaller amount or longer term.').attr('class', 'dbl-calc-note danger');
			else if (dti > 36 || amount > REVIEW_AMOUNT) $note.text('Likely to be reviewed by an underwriter.').attr('class', 'dbl-calc-note warning');
			else $note.text('Looks good - likely to be approved instantly.').attr('class', 'dbl-calc-note success');
		} else {
			$('#calc-dti').text('—');
			$note.text('Enter your income below to see your estimated debt-to-income ratio.').attr('class', 'dbl-calc-note');
		}
	}

	function markStep() {
		var step = 1;
		if ($('#loan-amount').val() && $('#loan-term').val()) step = 2;
		if ($('#loan-income').val() || $('#loan-purpose').val()) step = 3;
		$('#loan-stepper li').each(function (i) {
			$(this).toggleClass('active', i < step);
		});
	}

	$(function () {
		if (!$('#loan-apply-form').length) return;
		$('input[name=loanType]').on('change', function () { syncProduct(true); markStep(); });
		$('#loan-amount-range').on('input change', function () { $('#loan-amount').val(this.value); recalc(); markStep(); });
		$('#loan-term-range').on('input change', function () { $('#loan-term').val(this.value); recalc(); markStep(); });
		$('#loan-amount').on('input', function () { $('#loan-amount-range').val(this.value); recalc(); markStep(); });
		$('#loan-term').on('input', function () { $('#loan-term-range').val(this.value); recalc(); markStep(); });
		$('#loan-income, #loan-debts, #loan-purpose').on('input', function () { recalc(); markStep(); });
		// A fresh form carries the USD default amount; show the display-currency default instead
		if (fx.rate !== 1 && !fx.original) $('#loan-amount').val(current().defaultAmount);
		syncProduct(false, true);
		markStep();
	});
})(jQuery);
