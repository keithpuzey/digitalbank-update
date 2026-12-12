<%@ page language="java" contentType="text/html; charset=UTF-8" pageEncoding="UTF-8"%>
<%-- Front door of the server: send visitors to the demo environments landing page of the bank application. --%>
<% response.sendRedirect(request.getContextPath() + "/bank/"); %>
