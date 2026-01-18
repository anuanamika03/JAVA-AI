package com.vaadin.demo.views;

import com.vaadin.demo.AIConfig;
import com.vaadin.demo.AiAssistant;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.messages.MessageInput;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.orderedlayout.Scroller;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;
import com.vaadin.flow.theme.lumo.LumoUtility;
import com.vaadin.flow.component.upload.Upload;
import com.vaadin.flow.component.upload.receivers.MemoryBuffer;

import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.store.embedding.EmbeddingStore;

import org.vaadin.firitin.components.messagelist.MarkdownMessage;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.UUID;

@PageTitle("Chat")
@Route(value = "", layout = MainLayout.class)
public class ChatView extends VerticalLayout {

    private static final String AUDIT_DIR = "uploaded-docs";

    private String chatId = UUID.randomUUID().toString();
    private MessageInput messageInput = new MessageInput();

    public ChatView(
            AiAssistant aiAssistant,
            AIConfig aiConfig,
            EmbeddingStore<TextSegment> embeddingStore
    ) {

        Button newChatButton = new Button("New Chat");
        VerticalLayout messageList = new VerticalLayout();

        MemoryBuffer buffer = new MemoryBuffer();
        Upload upload = new Upload(buffer);

        setPadding(false);
        setSpacing(false);

        messageList.setSpacing(true);
        messageList.addClassNames(
                LumoUtility.Padding.Horizontal.SMALL,
                LumoUtility.Margin.Horizontal.AUTO,
                LumoUtility.MaxWidth.SCREEN_MEDIUM
        );

        /* =====================
           NEW CHAT
         ===================== */

        newChatButton.addClassName("new-chat-button");
        newChatButton.addClickListener(e -> {
            chatId = UUID.randomUUID().toString();
            messageList.removeAll();
            focusMessageInput();
        });

        /* =====================
           UPLOAD CONFIG
         ===================== */

        upload.setAcceptedFileTypes("application/pdf");
        upload.setAutoUpload(true);
        upload.setDropAllowed(true);
        upload.setMaxFiles(1);
        upload.setWidthFull();
        upload.setUploadButton(new Button("Upload PDF"));

        upload.addSucceededListener(event -> {
            try {

                // ---------- AUDIT STORAGE ----------
                Path auditPath = Path.of(AUDIT_DIR);
                Files.createDirectories(auditPath);

                String fileName = event.getFileName();
                Path filePath = auditPath.resolve(fileName);

                // copy stream once
                try (InputStream uploadStream = buffer.getInputStream()) {
                    Files.copy(
                            uploadStream,
                            filePath,
                            StandardCopyOption.REPLACE_EXISTING
                    );
                }

                // ---------- INGEST DIRECTLY FROM UPLOAD ----------
                try (InputStream ingestStream =
                             Files.newInputStream(filePath)) {

                    aiConfig.ingestUploadedDocument(
                            ingestStream,
                            embeddingStore
                    );
                }

                Notification.show(
                        "PDF uploaded, indexed & archived",
                        3000,
                        Notification.Position.BOTTOM_END
                );

            } catch (Exception ex) {
                ex.printStackTrace();
                Notification.show(
                        "PDF processing failed",
                        4000,
                        Notification.Position.BOTTOM_END
                );
            }
        });

        /* =====================
           MESSAGE INPUT
         ===================== */

        messageInput.setWidthFull();
        messageInput.addClassNames(
                LumoUtility.Padding.Horizontal.LARGE,
                LumoUtility.Padding.Vertical.MEDIUM,
                LumoUtility.Margin.Horizontal.AUTO,
                LumoUtility.MaxWidth.SCREEN_MEDIUM
        );

        messageInput.addSubmitListener(e -> {

            String questionText = e.getValue();

            MarkdownMessage question = new MarkdownMessage(questionText);
            question.addClassName("you");

            MarkdownMessage answer = new MarkdownMessage("Assistant");
            answer.getElement().executeJs("this.scrollIntoView()");

            messageList.add(question);
            messageList.add(answer);

            aiAssistant.chat(chatId, questionText)
                    .onNext(answer::appendMarkdownAsync)
                    .onError(Throwable::printStackTrace)
                    .start();
        });

        /* =====================
           PAGE LAYOUT
         ===================== */

        add(newChatButton);
        add(upload);

        Scroller scroller = new Scroller(messageList);
        scroller.setWidthFull();
        scroller.addClassName(LumoUtility.AlignContent.END);

        addAndExpand(scroller);
        add(messageInput);

        focusMessageInput();
    }

    private void focusMessageInput() {
        messageInput.getElement().executeJs(
                "requestAnimationFrame(() => " +
                        "this.querySelector('vaadin-text-area').focus())"
        );
    }
}
