package io.digisic.bank.model;

import java.util.Date;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import org.springframework.format.annotation.DateTimeFormat;
import com.fasterxml.jackson.annotation.JsonFormat;

import io.digisic.bank.model.enums.NotificationType;
import io.digisic.bank.model.security.Users;

@Entity
public class Notification {
	
	@Id
	@GeneratedValue(strategy=GenerationType.IDENTITY)
	@Column(name="id", nullable=false, updatable=false)
	private Long id;
	
	String content;
	NotificationType notificationType;

	@JsonFormat(pattern="yyyy-MM-dd'T'hh:mm")
	@DateTimeFormat(pattern="yyyy-MM-dd'T'hh:mm")
	private Date timestamp;
	
	@ManyToOne (fetch = FetchType.EAGER)
    @JoinColumn(name = "user_id")
    private Users users;

	/* Null for notifications created before read tracking existed; treated as unread. */
	@Column(name = "is_read")
	private Boolean read;

	/* Optional in-app path (relative to the context path) the notification opens, e.g. "/billpay". */
	@Column(name = "link", length = 200)
	private String link;

	public boolean isRead() {
		return Boolean.TRUE.equals(read);
	}
	public void setRead(boolean read) {
		this.read = read;
	}

	public String getLink() {
		return link;
	}
	public void setLink(String link) {
		this.link = link;
	}

	/* Type with a fallback so old rows without a type still render. */
	public NotificationType getDisplayType() {
		return notificationType == null ? NotificationType.ALERT : notificationType;
	}
	
	public Users getUsers() {
		return users;
	}
	public void setUsers(Users users) {
		this.users = users;
	}
	
	public String getContent() {
		return content;
	}
	public void setContent(String content) {
		this.content = content;
	}
	
	public NotificationType getNotificationType() {
		return notificationType;
	}
	public void setNotificationType(NotificationType notificationType) {
		this.notificationType = notificationType;
	}
	
	public Date getTimestamp() {
		return timestamp;
	}
	public void setTimestamp(Date timestamp) {
		this.timestamp = timestamp;
	}
	
	public Long getId() {
		return id;
	}
	public void setId(Long id) {
		this.id = id;
	}

	@Override
	public String toString() {
		return "Notification [notificationId=" + id + ", content=" + content + ", notificationType="
				+ notificationType + ", timestamp=" + timestamp + ", userProfile=" + users.getId() + "]";
	}
}
