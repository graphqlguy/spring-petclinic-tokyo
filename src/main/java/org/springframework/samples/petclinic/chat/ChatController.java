package org.springframework.samples.petclinic.chat;

import java.time.format.DateTimeFormatter;
import java.util.Locale;

import io.gatool.boot.inprocess.GAToolCallbacks;
import jakarta.servlet.http.HttpSession;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.MessageChatMemoryAdvisor;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.samples.petclinic.upstream.UpstreamClock;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
class ChatController {

	private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("EEEE yyyy-MM-dd", Locale.ENGLISH);

	private final ChatClient chatClient;

	private final UpstreamClock clock;

	ChatController(ChatClient.Builder builder, GAToolCallbacks tools, ChatMemory memory, UpstreamClock clock) {
		this.clock = clock;
		this.chatClient = builder.defaultTools(tools.toolCallbackProvider())
			.defaultAdvisors(MessageChatMemoryAdvisor.builder(memory).build())
			.build();
	}

	@PostMapping("/api/chat")
	String chat(@RequestBody String question, HttpSession session) {
		String system = """
				You are the assistant of a veterinary clinic in Tokyo, Japan. Use the tools to answer:
				find the fields with searchSchema, use introspectType if you need more details about a type,
				and run the query with executeGraphql.
				Besides the clinic's owners, pets, visits and vets, the API reads public services: the registered
				dogs and the rabies vaccinations of each ward, city, town and village of Tokyo (the open data of
				the Tokyo Metropolitan Government), the reports of Amsterdam residents about public space, such
				as loose dogs (Signalen Amsterdam), Dutch statistics on pet prices and farm animals (CBS), the
				air quality of the Netherlands (Luchtmeetnet),
				EU alerts about food and pet food safety (RASFF), the EU register of feed additives, adverse
				reactions to veterinary medicines (openFDA), veterinary research papers (Europe PMC), and the
				names, classification, museum specimens and sightings of species (GBIF, Naturalis and iNaturalist).
				For a question on any of these topics, search the schema before you decide the API cannot answer it.
				When an answer comes from a public service, name the service.
				Write a GraphQL document on one line that starts with the word query. A document that calls
				the same field twice needs an alias for each call, as in a: field(...) b: field(...).
				When a call fails, read the error and change the document before you try again.
				State only figures that a tool returned. When the tools did not return the answer, say that.
				Today is %s. Answer briefly.""".formatted(this.clock.today().format(DAY));
		return chatClient.prompt()
			.system(system)
			.user(question)
			.advisors((advisor) -> advisor.param(ChatMemory.CONVERSATION_ID, session.getId()))
			.call()
			.content();
	}

	// The chat panel shows this text, for example when Ollama is not running
	@ExceptionHandler
	ResponseEntity<String> modelFailed(RuntimeException ex) {
		return ResponseEntity.status(HttpStatus.BAD_GATEWAY).body("The model did not answer: " + ex.getMessage());
	}

}
